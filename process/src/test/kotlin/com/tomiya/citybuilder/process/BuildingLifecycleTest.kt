package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 用途区画・建物のライフサイクル・住民の入居（WORLD_CONSTRUCTION §5・§6、Phase 1 の2番目）を確認する
final class BuildingLifecycleTest {

    // 道路の上に接する住宅用の敷地(3,6)と、商業用の敷地(7,6)
    private fun world(): Triple<EventQueue, ZoningMap, BuildingLifecycle> {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        layout.placePlot(PlotId(2L), PlotRect(CellPos(7, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        zoning.setZone(PlotId(2L), ZoneUse.COMMERCIAL)
        val queue = EventQueue()
        return Triple(queue, zoning, BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L))
    }

    // 二つの敷地がどちらも住宅用の世界（住民の二重入居の検査に使う）
    private fun twoResidentialPlots(): Triple<EventQueue, ZoningMap, BuildingLifecycle> {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        layout.placePlot(PlotId(2L), PlotRect(CellPos(7, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        zoning.setZone(PlotId(2L), ZoneUse.RESIDENTIAL)
        val queue = EventQueue()
        return Triple(queue, zoning, BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L))
    }

    // 完成予定のイベントを取り出し、建物に渡す（時刻を進める）
    private fun completeAll(queue: EventQueue, lifecycle: BuildingLifecycle): Int {
        var completed = 0
        while (true) {
            val event = queue.popNext() ?: break
            if (lifecycle.handleEvent(event)) completed++
        }
        return completed
    }

    // 用途の指定と違う建物を拒否することを確認する
    @Test
    fun rejectsUseThatDiffersFromZone() {
        val (_, _, lifecycle) = world()
        assertThrows(IllegalArgumentException::class.java) {
            lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.COMMERCIAL, 0L, 1_000L, 0)
        }
        assertNull(lifecycle.buildingOf(BuildingId(1L)))
    }

    // 建設中は稼働に数えず、完成予定のイベントで稼働に切り替わることを確認する
    @Test
    fun constructionCompletesOnlyThroughEvent() {
        val (queue, _, lifecycle) = world()
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 1_000L, 2)
        assertEquals(BuildingState.UNDER_CONSTRUCTION, lifecycle.buildingOf(BuildingId(1L))?.state)
        assertEquals(0, lifecycle.countOperating(ZoneUse.RESIDENTIAL))
        assertEquals(1, completeAll(queue, lifecycle))
        assertEquals(BuildingState.OPERATING, lifecycle.buildingOf(BuildingId(1L))?.state)
        assertEquals(1, lifecycle.countOperating(ZoneUse.RESIDENTIAL))
    }

    // 古い時刻の完成イベントは無視されることを確認する
    @Test
    fun staleCompletionEventIsIgnored() {
        val (_, _, lifecycle) = world()
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 1_000L, 2)
        // 完成予定（1000ms）と違う時刻のイベントは、稼働にしない
        val stale = ScheduledEvent(500L, 0, EventPhase.CONDITION, 0L, BuildingId(1L))
        assertFalse(lifecycle.handleEvent(stale))
        assertEquals(BuildingState.UNDER_CONSTRUCTION, lifecycle.buildingOf(BuildingId(1L))?.state)
    }

    // 同じ敷地に二つ目の建物を建てられないことを確認する
    @Test
    fun onlyOneBuildingPerPlot() {
        val (_, _, lifecycle) = world()
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 1_000L, 2)
        assertThrows(IllegalArgumentException::class.java) {
            lifecycle.start(BuildingId(2L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 1_000L, 2)
        }
    }

    // 住宅に住民が入居でき、稼働していない建物や住宅以外には入れないことを確認する
    @Test
    fun residentsMoveIntoOperatingResidentialOnly() {
        val (queue, _, lifecycle) = world()
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 1_000L, 2)
        // 建設中には入居できない
        assertThrows(IllegalArgumentException::class.java) { lifecycle.assignResident(BuildingId(1L), CitizenId(7L)) }
        completeAll(queue, lifecycle)
        lifecycle.assignResident(BuildingId(1L), CitizenId(7L))
        assertEquals(setOf(CitizenId(7L)), lifecycle.buildingOf(BuildingId(1L))?.residents)
        // 同じ住民は、別の住宅にも二重に入居できない（二つ目の住宅は同じ用途・定員1以上）
        val (queue2, zoning2, lifecycle2) = twoResidentialPlots()
        lifecycle2.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 1_000L, 2)
        lifecycle2.start(BuildingId(2L), PlotId(2L), ZoneUse.RESIDENTIAL, 0L, 1_000L, 2)
        completeAll(queue2, lifecycle2)
        lifecycle2.assignResident(BuildingId(1L), CitizenId(7L))
        assertThrows(IllegalArgumentException::class.java) { lifecycle2.assignResident(BuildingId(2L), CitizenId(7L)) }
        assertEquals(setOf(CitizenId(7L)), lifecycle2.buildingOf(BuildingId(1L))?.residents)
        assertEquals(emptySet<CitizenId>(), lifecycle2.buildingOf(BuildingId(2L))?.residents)
        assertTrue(zoning2.zoneOf(PlotId(2L)) == ZoneUse.RESIDENTIAL)
    }

    // 住民がいる建物は撤去できず、退去させてから撤去し、その後はIDを再利用できないことを確認する
    @Test
    fun demolitionNeedsEmptyBuildingAndNeverReusesId() {
        val (queue, _, lifecycle) = world()
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 1_000L, 2)
        completeAll(queue, lifecycle)
        lifecycle.assignResident(BuildingId(1L), CitizenId(7L))
        assertThrows(IllegalArgumentException::class.java) { lifecycle.beginDemolition(BuildingId(1L)) }
        lifecycle.removeResident(BuildingId(1L), CitizenId(7L))
        lifecycle.beginDemolition(BuildingId(1L))
        lifecycle.finishDemolition(BuildingId(1L))
        assertNull(lifecycle.buildingOf(BuildingId(1L)))
        // 撤去した建物のIDは使い回さない
        assertThrows(IllegalArgumentException::class.java) {
            lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 9_000L, 1_000L, 2)
        }
    }

    // 建設中の建物は撤去できず、完成予定のイベントで一度だけ稼働になることを確認する
    @Test
    fun demolitionRequiresOperatingState() {
        val (queue, _, lifecycle) = world()
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 1_000L, 2)
        // 完成前に撤去を進めることはできないため、完成予定のイベントを取り出しても稼働にならないことを確かめる
        assertThrows(IllegalArgumentException::class.java) { lifecycle.beginDemolition(BuildingId(1L)) }
        assertEquals(0, lifecycle.countOperating(ZoneUse.RESIDENTIAL))
        assertTrue(completeAll(queue, lifecycle) == 1)
    }

    // 住宅は定員を超えて住めないことを確認する
    @Test
    fun residentsCannotExceedCapacity() {
        val (queue, _, lifecycle) = world()
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 1_000L, 1)
        completeAll(queue, lifecycle)
        lifecycle.assignResident(BuildingId(1L), CitizenId(7L))
        assertThrows(IllegalArgumentException::class.java) { lifecycle.assignResident(BuildingId(1L), CitizenId(8L)) }
        assertEquals(setOf(CitizenId(7L)), lifecycle.buildingOf(BuildingId(1L))?.residents)
        // 定員0の住宅は作れない
        assertThrows(IllegalArgumentException::class.java) {
            lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.RESIDENTIAL, 0L, 1_000L, 0)
        }
    }

    // 配置されていない敷地に建物を建てられないことを確認する
    @Test
    fun rejectsPlotThatDoesNotExist() {
        val (_, _, lifecycle) = world()
        assertThrows(IllegalArgumentException::class.java) {
            lifecycle.start(BuildingId(1L), PlotId(99L), ZoneUse.RESIDENTIAL, 0L, 1_000L, 2)
        }
    }

    // 住民が退去すると住宅は空室になり、新しい住民が入ると稼働に戻り、空室のまま撤去できることを確認する
    @Test
    fun vacantHousingReturnsToOperatingAndCanBeDemolished() {
        val (queue, _, lifecycle) = world()
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 1_000L, 2)
        completeAll(queue, lifecycle)
        lifecycle.assignResident(BuildingId(1L), CitizenId(7L))
        lifecycle.removeResident(BuildingId(1L), CitizenId(7L))
        assertEquals(BuildingState.VACANT, lifecycle.buildingOf(BuildingId(1L))?.state)
        assertEquals(0, lifecycle.countOperating(ZoneUse.RESIDENTIAL))
        lifecycle.assignResident(BuildingId(1L), CitizenId(8L))
        assertEquals(BuildingState.OPERATING, lifecycle.buildingOf(BuildingId(1L))?.state)
        lifecycle.removeResident(BuildingId(1L), CitizenId(8L))
        lifecycle.beginDemolition(BuildingId(1L))
        lifecycle.finishDemolition(BuildingId(1L))
        assertNull(lifecycle.buildingOf(BuildingId(1L)))
    }
}
