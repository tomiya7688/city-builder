package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 勤務先を失った住民が、差分の検出と空きの有無に従って再配属・求職中になることを確認する
final class WorkplaceReassignmentTest {

    // 敷地1〜3に事務所を用意し、稼働するまでイベントを進める
    private fun world(): BuildingLifecycle {
        val layout = CityLayout(TerrainGrid(30, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(20, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        layout.placePlot(PlotId(2L), PlotRect(CellPos(7, 6), 2, 2))
        layout.placePlot(PlotId(3L), PlotRect(CellPos(11, 6), 2, 2))
        val zoning = ZoningMap()
        listOf(1L, 2L, 3L).forEach { zoning.setZone(PlotId(it), ZoneUse.OFFICE) }
        val queue = EventQueue()
        return BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L).also { lifecycle ->
            lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.OFFICE, 0L, 10L, 0)
            lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.OFFICE, 0L, 10L, 0)
            lifecycle.start(BuildingId(3L), PlotId(3L), ZoneUse.OFFICE, 0L, 10L, 0)
            while (true) {
                val event = queue.popNext() ?: break
                lifecycle.handleEvent(event)
            }
        }
    }

    // 建物を撤去すると、そこの勤務者が検出され、別の空きに再配属されることを確認する
    @Test
    fun lostWorkersMoveToAnotherOpenJob() {
        val lifecycle = world()
        val employment = EmploymentRegistry(lifecycle, jobsPerBuilding = 1)
        val reassignment = WorkplaceReassignment(employment, lifecycle)
        employment.assign(CitizenId(7L), BuildingId(1L))
        assertEquals(0, reassignment.sync().lost.size)
        lifecycle.beginDemolition(BuildingId(1L))
        lifecycle.finishDemolition(BuildingId(1L))
        val report = reassignment.sync()
        assertEquals(listOf(CitizenId(7L)), report.lost)
        assertEquals(mapOf(CitizenId(7L) to BuildingId(2L)), report.reassigned)
        assertTrue(report.seeking.isEmpty())
        assertEquals(BuildingId(2L), employment.workplaceOf(CitizenId(7L)))
    }

    // 空きが無ければ求職中のままになり、空きができた時に再配属されることを確認する
    @Test
    fun seekingWorkersWaitUntilAJobOpens() {
        val lifecycle = world()
        val employment = EmploymentRegistry(lifecycle, jobsPerBuilding = 1)
        val reassignment = WorkplaceReassignment(employment, lifecycle)
        employment.assign(CitizenId(5L), BuildingId(1L))
        employment.assign(CitizenId(6L), BuildingId(2L))
        employment.assign(CitizenId(8L), BuildingId(3L))
        reassignment.sync()
        // 三つの勤務先を三人で埋めたまま、一つを撤去する
        lifecycle.beginDemolition(BuildingId(1L))
        lifecycle.finishDemolition(BuildingId(1L))
        val first = reassignment.sync()
        assertEquals(listOf(CitizenId(5L)), first.lost)
        assertEquals(listOf(CitizenId(5L)), first.seeking)
        // 別の勤務者が辞めれば空きができ、求職中の住民が入る。辞めた住民も差分では勤務を失ったと数える
        employment.leave(CitizenId(6L))
        val second = reassignment.sync()
        assertEquals(listOf(CitizenId(6L)), second.lost)
        assertEquals(mapOf(CitizenId(5L) to BuildingId(2L)), second.reassigned)
        assertEquals(listOf(CitizenId(6L)), second.seeking)
    }
}
