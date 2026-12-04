package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 需要の指標（住宅の空きと雇用）が、稼働中の建物だけから求まることを確認する
final class DemandReportTest {

    // 稼働中の住宅の空きと、稼働中の非住宅の雇用だけを数え、建設中は数えないことを確認する
    @Test
    fun countsOnlyOperatingBuildings() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        layout.placePlot(PlotId(2L), PlotRect(CellPos(7, 6), 2, 2))
        layout.placePlot(PlotId(3L), PlotRect(CellPos(3, 3), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        zoning.setZone(PlotId(2L), ZoneUse.COMMERCIAL)
        zoning.setZone(PlotId(3L), ZoneUse.COMMERCIAL)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 10L, 4)
        lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.COMMERCIAL, 0L, 10L, 0)
        lifecycle.start(BuildingId(3L), PlotId(3L), ZoneUse.COMMERCIAL, 0L, 10_000L, 0)
        while (true) {
            val event = queue.popNext() ?: break
            if (event.scheduledAtMs <= 10L) lifecycle.handleEvent(event)
        }
        lifecycle.assignResident(BuildingId(1L), CitizenId(7L))
        val report = DemandReport(lifecycle, jobsPerBuilding = 5)
        assertEquals(3, report.housingVacancy())
        assertEquals(5, report.jobs())
    }

    // 一棟あたりの雇用数が負の設定を拒否することを確認する
    @Test
    fun rejectsNegativeJobsPerBuilding() {
        val layout = CityLayout(TerrainGrid(1, 1, emptySet()))
        val zoning = ZoningMap()
        val lifecycle = BuildingLifecycle(EventQueue(), layout, zoning, SimulationClock(), 1_000L)
        assertThrows(IllegalArgumentException::class.java) { DemandReport(lifecycle, -1) }
    }
}
