package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 新しい住民は、住宅の空きと雇用の空きの少ない方までしか受け入れられないことを確認する
final class PopulationGrowthTest {

    // 住宅の空き2・雇用の空き1なら、来る3人のうち1人だけを受け入れ、その人には住宅と勤務先があることを確認する
    @Test
    fun admitsOnlyAsManyAsHousingAndJobsAllow() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        layout.placePlot(PlotId(2L), PlotRect(CellPos(7, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        zoning.setZone(PlotId(2L), ZoneUse.OFFICE)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 10L, 2)
        lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.OFFICE, 0L, 10L, 0)
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        val employment = EmploymentRegistry(lifecycle, jobsPerBuilding = 1)
        val demand = DemandReport(lifecycle, jobsPerBuilding = 1)
        val admitted = PopulationGrowth(lifecycle, employment).admit(listOf(CitizenId(1L), CitizenId(2L), CitizenId(3L)), demand)
        assertEquals(1, admitted)
        assertEquals(BuildingId(2L), employment.workplaceOf(CitizenId(1L)))
        assertEquals(setOf(CitizenId(1L)), lifecycle.buildingOf(BuildingId(1L))?.residents)
    }

    // 空室になった住宅の空きも住宅の空きとして数え、そこへ入居させられることを確認する
    @Test
    fun admitsIntoVacantHousing() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        layout.placePlot(PlotId(2L), PlotRect(CellPos(7, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        zoning.setZone(PlotId(2L), ZoneUse.OFFICE)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 10L, 1)
        lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.OFFICE, 0L, 10L, 0)
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        // 一人入って出た住宅は空室になる（定員1の空きが一つある）
        lifecycle.assignResident(BuildingId(1L), CitizenId(9L))
        lifecycle.removeResident(BuildingId(1L), CitizenId(9L))
        assertEquals(BuildingState.VACANT, lifecycle.buildingOf(BuildingId(1L))?.state)
        val employment = EmploymentRegistry(lifecycle, jobsPerBuilding = 1)
        val demand = DemandReport(lifecycle, jobsPerBuilding = 1)
        assertEquals(1, PopulationGrowth(lifecycle, employment).admit(listOf(CitizenId(1L), CitizenId(2L)), demand))
        assertEquals(BuildingState.OPERATING, lifecycle.buildingOf(BuildingId(1L))?.state)
        assertEquals(setOf(CitizenId(1L)), lifecycle.buildingOf(BuildingId(1L))?.residents)
        assertEquals(BuildingId(2L), employment.workplaceOf(CitizenId(1L)))
    }

    // 一人世帯の唯一の住民が退去すると、世帯の数が0になることを確認する
    @Test
    fun dismissingOnlyResidentRemovesOnePersonHousehold() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        layout.placePlot(PlotId(2L), PlotRect(CellPos(7, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        zoning.setZone(PlotId(2L), ZoneUse.OFFICE)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 10L, 1)
        lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.OFFICE, 0L, 10L, 0)
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        val employment = EmploymentRegistry(lifecycle, jobsPerBuilding = 1)
        val demand = DemandReport(lifecycle, jobsPerBuilding = 1)
        val households = HouseholdRegistry()
        val growth = PopulationGrowth(lifecycle, employment, households)
        assertEquals(1, growth.admit(listOf(CitizenId(1L)), demand))
        assertEquals(1, households.exportHouseholds().size)
        growth.dismiss(BuildingId(1L), CitizenId(1L))
        assertEquals(0, households.exportHouseholds().size)
        assertNull(lifecycle.residenceOf(CitizenId(1L)))
    }

    // 勤務先を持つ住民が退去すると、その勤務先の割り当てが外れて雇用の空きが一つ戻ることを確認する
    @Test
    fun dismissingResidentReleasesTheirJob() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        layout.placePlot(PlotId(2L), PlotRect(CellPos(7, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        zoning.setZone(PlotId(2L), ZoneUse.OFFICE)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 10L, 1)
        lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.OFFICE, 0L, 10L, 0)
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        val employment = EmploymentRegistry(lifecycle, jobsPerBuilding = 1)
        val demand = DemandReport(lifecycle, jobsPerBuilding = 1)
        val growth = PopulationGrowth(lifecycle, employment)
        assertEquals(1, employment.vacantJobs())
        assertEquals(1, growth.admit(listOf(CitizenId(1L)), demand))
        assertEquals(0, employment.vacantJobs())
        growth.dismiss(BuildingId(1L), CitizenId(1L))
        assertNull(employment.workplaceOf(CitizenId(1L)))
        assertEquals(1, employment.vacantJobs())
    }

    // 同じ住宅に勤務のある住民と勤務のない住民が住み、勤務のある方を退去させると、勤務が外れて世帯が2から1になり、残る住民の世帯と入居は残ることを確認する
    @Test
    fun dismissingEmployedResidentLeavesTheOtherResidentInPlace() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        layout.placePlot(PlotId(2L), PlotRect(CellPos(7, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        zoning.setZone(PlotId(2L), ZoneUse.OFFICE)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 10L, 2)
        lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.OFFICE, 0L, 10L, 0)
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        val employment = EmploymentRegistry(lifecycle, jobsPerBuilding = 1)
        val demand = DemandReport(lifecycle, jobsPerBuilding = 1)
        val households = HouseholdRegistry()
        val growth = PopulationGrowth(lifecycle, employment, households)
        // 勤務のある住民を受け入れ、勤務のない住民は同じ住宅へ直接入居させて世帯に登録する
        assertEquals(1, growth.admit(listOf(CitizenId(1L)), demand))
        lifecycle.assignResident(BuildingId(1L), CitizenId(2L))
        households.create(HouseholdId(2L))
        households.addMember(HouseholdId(2L), CitizenId(2L))
        assertEquals(2, households.exportHouseholds().size)
        assertEquals(0, employment.vacantJobs())
        growth.dismiss(BuildingId(1L), CitizenId(1L))
        assertNull(employment.workplaceOf(CitizenId(1L)))
        assertEquals(1, employment.vacantJobs())
        assertEquals(1, households.exportHouseholds().size)
        assertEquals(setOf(CitizenId(2L)), households.membersOf(HouseholdId(2L)))
        assertEquals(setOf(CitizenId(2L)), lifecycle.buildingOf(BuildingId(1L))?.residents)
        assertNull(lifecycle.residenceOf(CitizenId(1L)))
    }

    // 住民のいる住宅は撤去できず、全員を退去させると勤務も外れて撤去できることを確認する
    @Test
    fun dismissAllFreesTheHouseForDemolition() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        layout.placePlot(PlotId(2L), PlotRect(CellPos(7, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        zoning.setZone(PlotId(2L), ZoneUse.OFFICE)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 10L, 2)
        lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.OFFICE, 0L, 10L, 0)
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        val employment = EmploymentRegistry(lifecycle, jobsPerBuilding = 2)
        val growth = PopulationGrowth(lifecycle, employment)
        growth.admit(listOf(CitizenId(1L), CitizenId(2L)), DemandReport(lifecycle, jobsPerBuilding = 2))
        assertThrows(IllegalArgumentException::class.java) { lifecycle.beginDemolition(BuildingId(1L)) }
        assertEquals(2, growth.dismissAll(BuildingId(1L)))
        assertNull(employment.workplaceOf(CitizenId(1L)))
        assertThrows(IllegalArgumentException::class.java) { growth.dismissAll(BuildingId(1L)) }
        lifecycle.beginDemolition(BuildingId(1L))
    }
}
