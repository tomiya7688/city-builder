package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 勤務先の割り当てが、稼働中の非住宅と雇用の空きに従い、撤去された勤務先の記録を残さないことを確認する
final class EmploymentRegistryTest {

    // 敷地1と2に事務所の敷地を用意し、建物の状態を扱える形で返す
    private fun world(): Pair<BuildingLifecycle, EventQueue> {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        layout.placePlot(PlotId(2L), PlotRect(CellPos(7, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.OFFICE)
        zoning.setZone(PlotId(2L), ZoneUse.OFFICE)
        val queue = EventQueue()
        return BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L) to queue
    }

    // 稼働中の勤務先に雇用の空きまで割り当て、それ以上は拒否されることを確認する
    @Test
    fun assignsUntilJobsRunOut() {
        val (lifecycle, queue) = world()
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.OFFICE, 0L, 10L, 0)
        queue.popNext()?.let { lifecycle.handleEvent(it) }
        val employment = EmploymentRegistry(lifecycle, jobsPerBuilding = 2)
        assertEquals(2, employment.vacantJobs())
        employment.assign(CitizenId(7L), BuildingId(1L))
        employment.assign(CitizenId(8L), BuildingId(1L))
        assertEquals(0, employment.vacantJobs())
        assertThrows(IllegalArgumentException::class.java) { employment.assign(CitizenId(9L), BuildingId(1L)) }
        employment.leave(CitizenId(7L))
        assertNull(employment.workplaceOf(CitizenId(7L)))
        assertEquals(1, employment.vacantJobs())
    }

    // 勤務者のいる勤務先を撤去すると、勤務者は勤務先を失い、別の勤務先を選べることを確認する
    @Test
    fun demolishedWorkplaceFreesItsWorkers() {
        val (lifecycle, queue) = world()
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.OFFICE, 0L, 10L, 0)
        lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.OFFICE, 0L, 10L, 0)
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        val employment = EmploymentRegistry(lifecycle, jobsPerBuilding = 2)
        employment.assign(CitizenId(7L), BuildingId(1L))
        // 撤去の経路（撤去中にし、消す）を通す
        lifecycle.beginDemolition(BuildingId(1L))
        lifecycle.finishDemolition(BuildingId(1L))
        assertNull(employment.workplaceOf(CitizenId(7L)))
        assertEquals(2, employment.vacantJobs())
        employment.assign(CitizenId(7L), BuildingId(2L))
        assertEquals(BuildingId(2L), employment.workplaceOf(CitizenId(7L)))
        assertEquals(1, employment.vacantJobs())
    }

    // 建設中の建物や住宅は勤務先にできないことを確認する
    @Test
    fun rejectsNonWorkplaces() {
        val (lifecycle, _) = world()
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.OFFICE, 0L, 10_000L, 0)
        val employment = EmploymentRegistry(lifecycle, jobsPerBuilding = 2)
        assertThrows(IllegalArgumentException::class.java) { employment.assign(CitizenId(7L), BuildingId(1L)) }
    }
}
