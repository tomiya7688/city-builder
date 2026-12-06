package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId
import com.tomiya.citybuilder.shared.OccupancyRecord
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 都市の全部品（道路・敷地・建物・到達予約・経路・占有）の保存と復元が、同じ状態に戻ることを確認する
final class WorldSnapshotterTest {

    // 交通の網: 歩道(1) → 横断歩道(2)（競合領域C）、横断歩道 → 歩道（閉鎖する）
    private val sidewalk = Segment(SegmentId(1L), 10_000L, capacity = 50)
    private val crosswalk = Segment(SegmentId(2L), 12_000L, capacity = 20)
    private val zone = ConflictZoneId(1L)
    private val enter = Boundary(BoundaryId(10L), sidewalk.id, crosswalk.id, zone)
    private val leave = Boundary(BoundaryId(11L), crosswalk.id, sidewalk.id, zone)
    private val graph = TrafficGraph.create(listOf(sidewalk, crosswalk), listOf(enter, leave), setOf(zone))

    // 都市を作る（道路と敷地・建物（稼働と建設中）・到達予約・経路・占有・閉鎖を入れる）
    private fun richWorld(): WorldParts {
        val clock = SimulationClock(0L)
        val registry = GroupRegistry()
        val queue = EventQueue()
        // 網・配置・建物・予約・経路・台帳を、同じ網の上に組み立てる
        val layout = CityLayout(TerrainGrid(20, 20, setOf(CellPos(10, 2))))
        val zoning = ZoningMap()
        val parts = WorldParts(
            clock,
            registry,
            queue,
            graph,
            layout,
            zoning,
            BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L),
            ArrivalScheduler(queue),
            TripRouteTable(),
            CapacityLedger(graph),
            HouseholdRegistry(),
        )
        parts.layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        parts.layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        parts.layout.placePlot(PlotId(2L), PlotRect(CellPos(7, 6), 2, 2))
        parts.zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        parts.zoning.setZone(PlotId(2L), ZoneUse.COMMERCIAL)
        // 稼働中の住宅（住民7が住む）と、建設中の商業建物
        parts.lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 400L, 2)
        parts.lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.COMMERCIAL, 0L, 5_000L, 0)
        // 稼働になる完成イベント（時刻400）を取り出し、時計を進めて建物に渡す
        val completion = queue.popNext()!!
        clock.advanceTo(completion.scheduledAtMs)
        check(parts.lifecycle.handleEvent(completion))
        parts.lifecycle.assignResident(BuildingId(1L), CitizenId(7L))
        // 住民7の世帯（住民8も同じ世帯）
        parts.households.create(HouseholdId(1L))
        parts.households.addMember(HouseholdId(1L), CitizenId(7L))
        parts.households.addMember(HouseholdId(1L), CitizenId(8L))
        // 歩道上の個体の到達予約（区間の終端）と経路
        registry.register(EntityId(1L), GroupKey(sidewalk.id.raw, enter.id.raw, 0L))
        parts.routes.assign(EntityId(1L), TripRoute(crosswalk.id, 0L, listOf(enter)))
        parts.scheduler.start(EntityId(1L), TravelPrediction(sidewalk.lengthMm, 0L, 0L, 1_000L))
        // 横断歩道に二人入り、閉鎖を一つ行う（この個体の経路は無い）
        parts.ledger.admit(enter, 2)
        parts.routes.close(leave, graph, registry)
        return parts
    }

    // 保存して復元すると、保存値がそのまま再現され、各部品が使える状態に戻ることを確認する
    @Test
    fun richWorldRoundTripsAndStillWorks() {
        val original = richWorld()
        val snapshot = WorldSnapshotter().capture(original)
        val restored = WorldSnapshotter().restore(snapshot, graph)
        assertEquals(snapshot, WorldSnapshotter().capture(restored))
        assertEquals(400L, restored.clock.tick)
        assertEquals(setOf(CitizenId(7L)), restored.lifecycle.buildingOf(BuildingId(1L))?.residents)
        assertEquals(BuildingState.UNDER_CONSTRUCTION, restored.lifecycle.buildingOf(BuildingId(2L))?.state)
        assertEquals(enter, restored.routes.nextBoundary(EntityId(1L)))
        assertEquals(HouseholdId(1L), restored.households.householdOf(CitizenId(8L)))
        assertEquals(18, restored.ledger.freeSlots(crosswalk.id))
        assertTrue(restored.routes.closedBoundaries().contains(leave.id))
        // 復元した予約は元と同じ到達を起こす。先頭は建物2の完成（5000ms）なので、先にそれを取り出す
        val firstEvent = restored.queue.popNext()!!
        assertEquals(BuildingId(2L), firstEvent.payload)
        assertEquals(EntityId(1L) to 10_000L, restored.scheduler.popNextArrival())
    }

    // 建設中の建物の完成予定が無い保存は、復元で拒否されることを確認する
    @Test
    fun restoreRejectsBuildingWithoutCompletionEvent() {
        val snapshot = WorldSnapshotter().capture(richWorld())
        val broken = snapshot.copy(events = snapshot.events.filter { it.payloadKind != WorldSnapshotter.KIND_BUILDING })
        assertThrows(IllegalArgumentException::class.java) { WorldSnapshotter().restore(broken, graph) }
    }

    // 到達予約に対応するイベントが無い保存は、復元で拒否されることを確認する
    @Test
    fun restoreRejectsArrivalWithoutEvent() {
        val snapshot = WorldSnapshotter().capture(richWorld())
        val broken = snapshot.copy(events = snapshot.events.filter { it.payloadKind != WorldSnapshotter.KIND_ENTITY })
        assertThrows(IllegalArgumentException::class.java) { WorldSnapshotter().restore(broken, graph) }
    }

    // 網に無い境界を経路に持つ保存は、復元で拒否されることを確認する
    @Test
    fun restoreRejectsRouteThroughUnknownBoundary() {
        val snapshot = WorldSnapshotter().capture(richWorld())
        val broken = snapshot.copy(routes = listOf(snapshot.routes.first().copy(boundaries = listOf(999L))))
        assertThrows(IllegalArgumentException::class.java) { WorldSnapshotter().restore(broken, graph) }
    }

    // 整数・個体・建物以外の内容の予約は、保存を例外で止めることを確認する
    @Test
    fun captureRefusesOtherPayloads() {
        val parts = WorldParts.empty(SimulationClock(), GroupRegistry(), EventQueue())
        parts.queue.schedule(1_000L, 0, EventPhase.MOVE_COMPLETE, "text")
        assertThrows(IllegalArgumentException::class.java) { WorldSnapshotter().capture(parts) }
    }

    // 時刻より前の予約を含む保存は、復元で拒否されることを確認する
    @Test
    fun restoreRejectsEventBeforeSnapshotTick() {
        val snapshot = WorldSnapshotter().capture(richWorld())
        val broken = snapshot.copy(tick = 9_000_000L)
        assertThrows(IllegalArgumentException::class.java) { WorldSnapshotter().restore(broken, graph) }
    }

    // 空の都市（何も置かれていない）も、保存して復元すると同じ値になることを確認する
    @Test
    fun emptyWorldRoundTrips() {
        val snapshot = WorldSnapshotter().capture(WorldParts.empty(SimulationClock(), GroupRegistry(), EventQueue()))
        val restored = WorldSnapshotter().restore(snapshot, graph)
        assertEquals(snapshot, WorldSnapshotter().capture(restored))
    }

    // 占有を退出させて0に戻した後も、保存と復元が通ることを確認する
    @Test
    fun occupancyLeftAtZeroStillRoundTrips() {
        val parts = richWorld()
        parts.ledger.leave(crosswalk.id, zone, 2)
        val snapshot = WorldSnapshotter().capture(parts)
        assertEquals(emptyList<OccupancyRecord>(), snapshot.occupancy)
        assertEquals(snapshot, WorldSnapshotter().capture(WorldSnapshotter().restore(snapshot, graph)))
    }

    // 到達予約の区間長が網の区間長と違う保存は、復元で拒否されることを確認する
    @Test
    fun restoreRejectsArrivalLengthThatDisagreesWithNetwork() {
        val snapshot = WorldSnapshotter().capture(richWorld())
        val broken = snapshot.copy(arrivals = snapshot.arrivals.map { it.copy(segmentLengthMm = 1L) })
        assertThrows(IllegalArgumentException::class.java) { WorldSnapshotter().restore(broken, graph) }
    }
}
