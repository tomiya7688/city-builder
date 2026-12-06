package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 時刻の進行で、建物が完成して通知が残り、到達が予約から外れることを確かめる
final class WorldStepRunnerTest {

    // 目標の時刻まで進めると、完成が稼働になり通知が残り、時計が目標に合うことを確認する
    @Test
    fun advancingCompletesBuildingAndNotifies() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        val queue = EventQueue()
        val clock = SimulationClock()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        val parts = WorldParts(clock, GroupRegistry(), queue, TrafficGraph.create(emptyList(), emptyList(), emptySet()),
            layout, zoning, lifecycle, ArrivalScheduler(queue), TripRouteTable(), CapacityLedger(TrafficGraph.create(emptyList(), emptyList(), emptySet())),
            HouseholdRegistry())
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 300L, 2)
        val log = NotificationLog(10)
        val runner = WorldStepRunner(parts, log, null, 1_000L)
        assertEquals(0, runner.advanceTo(200L))
        assertEquals(BuildingState.UNDER_CONSTRUCTION, lifecycle.buildingOf(BuildingId(1L))?.state)
        assertEquals(1, runner.advanceTo(400L))
        assertEquals(BuildingState.OPERATING, lifecycle.buildingOf(BuildingId(1L))?.state)
        assertEquals(400L, clock.tick)
        assertEquals("建物 1 が完成しました", log.newest(1).single().message)
    }

    // 到達は予約から外れ、通過の後に残らないことを確認する
    @Test
    fun arrivalIsTakenOffSchedule() {
        val queue = EventQueue()
        val clock = SimulationClock()
        val graph = TrafficGraph.create(emptyList(), emptyList(), emptySet())
        val layout = CityLayout(TerrainGrid(1, 1, emptySet()))
        val zoning = ZoningMap()
        val scheduler = ArrivalScheduler(queue)
        val parts = WorldParts(clock, GroupRegistry(), queue, graph, layout, zoning,
            BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L), scheduler, TripRouteTable(), CapacityLedger(graph), HouseholdRegistry())
        scheduler.start(EntityId(1L), TravelPrediction(1_000L, 0L, 0L, 1_000L))
        WorldStepRunner(parts, NotificationLog(1), null, 1_000L).advanceTo(1_000L)
        assertNull(scheduler.predictionOf(EntityId(1L)))
        assertEquals(0, scheduler.trackedCount())
    }

    // 時刻を逆行させる進行は拒否されることを確認する
    @Test
    fun rejectsGoingBackwards() {
        val queue = EventQueue()
        val parts = WorldParts.empty(SimulationClock(500L), GroupRegistry(), queue)
        assertThrows(IllegalArgumentException::class.java) { WorldStepRunner(parts, NotificationLog(1), null, 1_000L).advanceTo(100L) }
    }

    // 空室になった住宅は、放棄の時刻が来るとステップ処理で放棄になり、通知されることを確認する
    @Test
    fun vacantHousingIsAbandonedByStepRunner() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        val queue = EventQueue()
        val clock = SimulationClock()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, clock, 1_000L)
        val graph = TrafficGraph.create(emptyList(), emptyList(), emptySet())
        val parts = WorldParts(clock, GroupRegistry(), queue, graph, layout, zoning, lifecycle,
            ArrivalScheduler(queue), TripRouteTable(), CapacityLedger(graph), HouseholdRegistry())
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 10L, 2)
        val log = NotificationLog(10)
        val runner = WorldStepRunner(parts, log, null, 1_000L)
        runner.advanceTo(10L)
        lifecycle.assignResident(BuildingId(1L), CitizenId(7L))
        lifecycle.removeResident(BuildingId(1L), CitizenId(7L))
        assertEquals(BuildingState.VACANT, lifecycle.buildingOf(BuildingId(1L))?.state)
        runner.advanceTo(1_010L)
        assertEquals(BuildingState.ABANDONED, lifecycle.buildingOf(BuildingId(1L))?.state)
        assertEquals("建物 1 が放棄されました", log.newest(1).single().message)
    }

    // 時刻が財政の期間をまたぐと、その数だけ税収と維持費が締められることを確認する
    @Test
    fun fiscalPeriodsSettleAsTheClockPasses() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        val zoning = ZoningMap()
        val queue = EventQueue()
        val clock = SimulationClock()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, clock, 1_000L)
        val treasury = Treasury(100L)
        val graph = TrafficGraph.create(emptyList(), emptyList(), emptySet())
        val parts = WorldParts(clock, GroupRegistry(), queue, graph, layout, zoning, lifecycle,
            ArrivalScheduler(queue), TripRouteTable(), CapacityLedger(graph), HouseholdRegistry(), treasury)
        val fiscal = FiscalPeriod(lifecycle, treasury, taxPerResident = 10L, businessTaxPerBuilding = 0L)
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        val runner = WorldStepRunner(parts, NotificationLog(1), fiscal, 1_000L)
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 10L, 2)
        // 建物を完成させてから住民を入れる（建設中には入居できない）
        runner.advanceTo(10L)
        lifecycle.assignResident(BuildingId(1L), CitizenId(7L))
        // 期間は 1000・2000・3000 の三回締められ、住民一人の住民税 10 が三回入る
        runner.advanceTo(3_500L)
        assertEquals(130L, treasury.balance())
        // 同じ時刻の進行を繰り返しても、締めを二重に数えない
        runner.advanceTo(3_500L)
        assertEquals(130L, treasury.balance())
        // 次の期間の締めが一回だけ増える
        runner.advanceTo(4_000L)
        assertEquals(140L, treasury.balance())
    }
}
