package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 改修中の建物が稼働を止め、勤務者の再配属と店舗の閉鎖に反映され、終わりの時刻に稼働へ戻ることを確認する
final class RenovationTest {

    // 敷地1〜3を用意し、指定の用途の建物を稼働まで進める
    private fun world(uses: Map<Long, ZoneUse>): Pair<BuildingLifecycle, EventQueue> {
        val layout = CityLayout(TerrainGrid(30, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(20, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        layout.placePlot(PlotId(2L), PlotRect(CellPos(7, 6), 2, 2))
        layout.placePlot(PlotId(3L), PlotRect(CellPos(11, 6), 2, 2))
        val zoning = ZoningMap()
        uses.forEach { (plot, use) -> zoning.setZone(PlotId(plot), use) }
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        // 住宅は定員が1以上必要なので、住宅だけ定員1で始める
        uses.forEach { (plot, use) ->
            lifecycle.start(BuildingId(plot), PlotId(plot), use, 0L, 10L, if (use == ZoneUse.RESIDENTIAL) 1 else 0)
        }
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        return lifecycle to queue
    }

    // 改修中の職場の勤務者は再配属され、別の空きへ移ることを確認する
    @Test
    fun renovatingWorkplaceSendsWorkersToAnotherJob() {
        val (lifecycle, _) = world(mapOf(1L to ZoneUse.OFFICE, 2L to ZoneUse.OFFICE))
        val employment = EmploymentRegistry(lifecycle, jobsPerBuilding = 1)
        val reassignment = WorkplaceReassignment(employment, lifecycle)
        employment.assign(CitizenId(5L), BuildingId(1L))
        reassignment.sync()
        lifecycle.beginRenovation(BuildingId(1L), nowMs = 100L, durationMs = 50L)
        assertEquals(BuildingState.RENOVATING, lifecycle.buildingOf(BuildingId(1L))?.state)
        val report = reassignment.sync()
        assertEquals(listOf(CitizenId(5L)), report.lost)
        assertEquals(BuildingId(2L), employment.workplaceOf(CitizenId(5L)))
    }

    // 改修中の商業が無ければ店舗は閉鎖し、改修が終われば開くことを確認する
    @Test
    fun renovatingShopClosesUntilItFinishes() {
        val (lifecycle, queue) = world(mapOf(1L to ZoneUse.COMMERCIAL))
        assertTrue(FacilityClosureSync(lifecycle).closures().isOpen(ActivityKind.SHOP))
        lifecycle.beginRenovation(BuildingId(1L), nowMs = 100L, durationMs = 50L)
        assertFalse(FacilityClosureSync(lifecycle).closures().isOpen(ActivityKind.SHOP))
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        assertEquals(BuildingState.OPERATING, lifecycle.buildingOf(BuildingId(1L))?.state)
        assertTrue(FacilityClosureSync(lifecycle).closures().isOpen(ActivityKind.SHOP))
    }

    // 稼働中でない建物の改修、改修の時間が 0 の時、二重の改修は拒否されることを確認する
    @Test
    fun invalidRenovationsAreRejected() {
        val (lifecycle, _) = world(mapOf(1L to ZoneUse.OFFICE))
        assertThrows(IllegalArgumentException::class.java) { lifecycle.beginRenovation(BuildingId(1L), 0L, 0L) }
        lifecycle.beginRenovation(BuildingId(1L), 0L, 10L)
        assertThrows(IllegalArgumentException::class.java) { lifecycle.beginRenovation(BuildingId(1L), 1L, 10L) }
        assertThrows(IllegalArgumentException::class.java) { lifecycle.beginRenovation(BuildingId(9L), 0L, 10L) }
    }

    // 改修中に住民がいなくなった住宅は、完了の時刻から空室になり、放棄の予定どおり放棄されることを確認する
    @Test
    fun residentialEmptiedDuringRenovationBecomesVacantAtCompletion() {
        val (lifecycle, queue) = world(mapOf(1L to ZoneUse.RESIDENTIAL))
        lifecycle.assignResident(BuildingId(1L), CitizenId(7L))
        lifecycle.beginRenovation(BuildingId(1L), nowMs = 100L, durationMs = 50L)
        lifecycle.removeResident(BuildingId(1L), CitizenId(7L))
        // 改修中は状態を変えず、完了の時刻に空室として判定する
        assertEquals(BuildingState.RENOVATING, lifecycle.buildingOf(BuildingId(1L))?.state)
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        // 放棄の予定（空室から1000ms後）まで進めた結果、空室の住宅は放棄になる
        assertEquals(BuildingState.ABANDONED, lifecycle.buildingOf(BuildingId(1L))?.state)
    }

    // 現在時刻より前の時刻から改修を始めようとすると拒否され、建物の状態は変わらないことを確認する
    @Test
    fun renovationCannotStartBeforeTheClock() {
        val (lifecycle, _) = world(mapOf(1L to ZoneUse.OFFICE))
        assertThrows(IllegalArgumentException::class.java) {
            lifecycle.beginRenovation(BuildingId(1L), nowMs = -1L, durationMs = 50L)
        }
        assertEquals(BuildingState.OPERATING, lifecycle.buildingOf(BuildingId(1L))?.state)
    }
}
