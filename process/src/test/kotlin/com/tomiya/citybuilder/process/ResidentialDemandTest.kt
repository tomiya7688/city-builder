package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// 住宅の需要が、流入希望と住宅の空きから求まることを確認する
final class ResidentialDemandTest {

    private fun demandWithVacancy(vacantSlots: Int): DemandReport {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 10L, vacantSlots)
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        return DemandReport(lifecycle, jobsPerBuilding = 1)
    }

    // 流入希望が住宅の空きより多いほど不足が大きく、需要バーが高くなることを確認する
    @Test
    fun shortageIsDesiredArrivalsMinusVacancy() {
        val demand = demandWithVacancy(vacantSlots = 2)
        val model = ResidentialDemand(inflow = InflowTarget(baseArrivals = 5L, jobsPullPercent = 0, satisfactionPercent = 100, taxBurdenPercent = 0), scale = 10L, attractivenessPercent = 100, affordabilityPercent = 100)
        assertEquals(3L, model.shortage(demand))
        assertEquals(30, model.bar(demand))
    }

    // 空き住戸が流入希望より多いと、不足は負で需要は0になることを確認する
    @Test
    fun surplusHousingGivesNoDemand() {
        val demand = demandWithVacancy(vacantSlots = 4)
        val model = ResidentialDemand(inflow = InflowTarget(baseArrivals = 2L, jobsPullPercent = 0, satisfactionPercent = 100, taxBurdenPercent = 0), scale = 10L, attractivenessPercent = 100, affordabilityPercent = 100)
        assertEquals(-2L, model.shortage(demand))
        assertEquals(0, model.bar(demand))
    }

    // 理由が不足の正負に合わせて、住宅の不足か空き住戸の多さを示すことを確認する
    @Test
    fun reasonExplainsTheBar() {
        val model = ResidentialDemand(inflow = InflowTarget(baseArrivals = 5L, jobsPullPercent = 0, satisfactionPercent = 100, taxBurdenPercent = 0), scale = 10L, attractivenessPercent = 100, affordabilityPercent = 100)
        assertEquals("住宅が不足しています", model.reason(demandWithVacancy(vacantSlots = 2)))
        assertEquals("空き住戸が多いです", model.reason(demandWithVacancy(vacantSlots = 6)))
    }

    // 雇用の数が増えると流入希望が増え、住宅の不足が大きくなることを確認する（住宅の空きは0）
    @Test
    fun jobsRaiseTheShortageThroughInflow() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.OFFICE)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.OFFICE, 0L, 10L, 0)
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        val demand = DemandReport(lifecycle, jobsPerBuilding = 10)
        val model = ResidentialDemand(inflow = InflowTarget(baseArrivals = 0L, jobsPullPercent = 50, satisfactionPercent = 100, taxBurdenPercent = 0), scale = 10L, attractivenessPercent = 100, affordabilityPercent = 100)
        assertEquals(5L, model.shortage(demand))
    }
}
