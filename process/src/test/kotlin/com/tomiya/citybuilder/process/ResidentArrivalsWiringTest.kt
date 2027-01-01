package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/*
{
  "責務": { "ResidentArrivalsWiringTest": "締めた期間ごとの住民の受け入れが、都市の組み立てに結ばれていることを確かめる" },
  "補足": ["住宅と雇用の空きがある時だけ入居し、無い時は一人も入らないことを確かめる"]
}
*/
final class ResidentArrivalsWiringTest {
    /*
    {
      "責務": { "build": "来る住民の数を指定して、道路と二つの敷地を置いた都市を組み立てる" },
      "引数": { "arrivals": "一期間に来る住民の数" },
      "戻り値": { "city": "検査用の都市" }
    }
    */
    private fun build(arrivals: Int): CityWorld {
        val city = CityWorld.create(
            clock = SimulationClock(),
            terrain = TerrainGrid(30, 20, emptySet()),
            recipes = listOf(ProductionRecipe(GoodCategory.INDUSTRIAL_MATERIAL, GoodCategory.DAILY_GOODS, 2L)),
            productionSlotUnits = 3L,
            purchaseQuantities = PurchaseQuantities(GoodCategory.entries.associateWith { 0L }),
            storeSlotUnits = 4L,
            economyPeriodMs = 10_000L,
            fiscalPeriodMs = 1_000L,
            taxPerResident = 0L,
            businessTaxPerBuilding = 0L,
            buildCost = 0L,
            notificationCapacity = 10,
            population = PopulationRules(jobsPerBuilding = 10, arrivalsPerPeriod = arrivals),
        )
        city.parts.layout.placeRoad(CellPos(0, 5), CellPos(20, 5))
        city.parts.layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        city.parts.layout.placePlot(PlotId(2L), PlotRect(CellPos(7, 6), 2, 2))
        city.parts.zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        city.parts.zoning.setZone(PlotId(2L), ZoneUse.COMMERCIAL)
        return city
    }

    /*
    {
      "責務": { "residentsMoveInWhenHousingAndJobsExist": "住宅と商業の建物があれば、締めた期間ごとに住民が入居し勤務先を得る" },
      "処理": [
        "住宅（定員 4）と商業を操業させる",
        "三つの財政の期間を締める",
        "最初に来た住民が住宅に入居し、勤務先を得ていることを確かめる"
      ]
    }
    */
    @Test
    fun residentsMoveInWhenHousingAndJobsExist() {
        val city = build(arrivals = 2)
        city.parts.lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 1L, 4)
        city.parts.lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.COMMERCIAL, 0L, 1L, 0)
        city.runner.advanceTo(3_000L)
        val first = CitizenId(ResidentArrivals.ARRIVAL_BASE)
        assertNotNull(city.parts.lifecycle.residenceOf(first))
        assertNotNull(city.employment.workplaceOf(first))
    }

    /*
    {
      "責務": { "nobodyMovesInWithoutJobs": "勤務先が無い時は、住宅があっても誰も入居しない（失業を生まない）" }
    }
    */
    @Test
    fun nobodyMovesInWithoutJobs() {
        val city = build(arrivals = 2)
        city.parts.lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 1L, 4)
        city.runner.advanceTo(3_000L)
        assertNull(city.parts.lifecycle.residenceOf(CitizenId(ResidentArrivals.ARRIVAL_BASE)))
    }

    /*
    {
      "責務": { "nobodyComesWhenArrivalsAreZero": "一期間に来る人数が 0 なら、住宅と勤務先があっても誰も来ない" }
    }
    */
    @Test
    fun nobodyComesWhenArrivalsAreZero() {
        val city = build(arrivals = 0)
        city.parts.lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 1L, 4)
        city.parts.lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.COMMERCIAL, 0L, 1L, 0)
        city.runner.advanceTo(3_000L)
        assertNull(city.parts.lifecycle.residenceOf(CitizenId(ResidentArrivals.ARRIVAL_BASE)))
    }

    /*
    {
      "責務": { "populationRulesRejectOutOfRangeValues": "雇用が 1 未満、または来る人数が範囲外の値を拒否する" }
    }
    */
    @Test
    fun populationRulesRejectOutOfRangeValues() {
        assertThrows { PopulationRules(jobsPerBuilding = 0) }
        assertThrows { PopulationRules(arrivalsPerPeriod = -1) }
        assertThrows { PopulationRules(arrivalsPerPeriod = ResidentArrivals.MAX_PER_PERIOD + 1) }
    }

    /*
    {
      "責務": { "assertThrows": "処理が IllegalArgumentException を投げることを確かめる" },
      "引数": { "block": "確かめる処理" }
    }
    */
    private fun assertThrows(block: () -> Unit) {
        try {
            block()
        } catch (expected: IllegalArgumentException) {
            return
        }
        throw AssertionError("IllegalArgumentException が投げられませんでした")
    }

    // 期待値 0.2 人/期なら 5期目に 1 人が来て、端数は捨てずに繰り越すことを確認する
    @Test
    fun fractionalArrivalsCarryOver() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        layout.placePlot(PlotId(2L), PlotRect(CellPos(7, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        zoning.setZone(PlotId(2L), ZoneUse.OFFICE)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 10L, 10)
        lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.OFFICE, 0L, 10L, 0)
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        val employment = EmploymentRegistry(lifecycle, jobsPerBuilding = 10)
        val arrivals = ResidentArrivals(PopulationGrowth(lifecycle, employment), lifecycle, 10, 200)
        assertEquals(listOf(0, 0, 0, 0, 1, 0, 0, 0, 0, 1), (0L until 10L).map { arrivals.admitForPeriod(it) })
    }
}
