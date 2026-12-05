package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 流入希望が、基礎の人数と雇用の数から求まることを確認する
final class InflowTargetTest {

    // 雇用が無ければ基礎の人数だけが流入希望になることを確認する
    @Test
    fun withoutJobsOnlyTheBaseArrives() {
        val lifecycle = BuildingLifecycle(EventQueue(), CityLayout(TerrainGrid(10, 10, emptySet())), ZoningMap(), SimulationClock(), 1_000L)
        val demand = DemandReport(lifecycle, jobsPerBuilding = 5)
        assertEquals(4L, InflowTarget(baseArrivals = 4L, jobsPullPercent = 50).desiredArrivals(demand))
    }

    // 雇用の数の百分率が基礎に足されることを確認する（雇用が10人分で、百分率50なら5人）
    @Test
    fun jobsAddAPercentageOfTheJobs() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.OFFICE)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.OFFICE, 0L, 100L, 0)
        queue.popNext()?.let { lifecycle.handleEvent(it) }
        val demand = DemandReport(lifecycle, jobsPerBuilding = 10)
        assertEquals(15L, InflowTarget(baseArrivals = 10L, jobsPullPercent = 50).desiredArrivals(demand))
    }

    // 負の基礎の人数は受け付けないことを確認する
    @Test
    fun rejectsNegativeBase() {
        assertThrows(IllegalArgumentException::class.java) { InflowTarget(baseArrivals = -1L, jobsPullPercent = 0) }
    }
}
