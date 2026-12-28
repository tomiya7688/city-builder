package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test

/*
{
  "責務": { "CityWorldPopulationRoundTripTest": "保存して復元した都市で、一棟あたりの雇用数と一期間に来る住民の数が保存時と同じに働くことを確かめる" },
  "処理": [
    "雇用数10・来る住民2の都市に住宅と商業を置き、保存する",
    "同じバランスの人口の値を渡して復元し、雇用の空きと住民の入居を確かめる"
  ],
  "補足": [
    "雇用数と来る住民の数は保存の中身ではなく、復元の引数（PopulationRules）から決まる",
    "バランスの値は検査用の仮の値"
  ]
}
*/
final class CityWorldPopulationRoundTripTest {

    // 検査で使う人口の値（一棟あたりの雇用数と一期間に来る住民の数）
    private val population = PopulationRules(jobsPerBuilding = 10, arrivalsPerPeriod = 2)

    /*
    {
      "責務": { "build": "住宅と商業を置いた、人口の値付きの都市を作る" },
      "処理": ["人口の値を渡して都市を組み立てる", "道路と二つの敷地を置き、用途を決める"],
      "戻り値": { "city": "検査用の都市" }
    }
    */
    private fun build(): CityWorld {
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
            population = population,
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
      "責務": { "saveAndRestoreKeepsJobsPerBuilding": "保存して復元した後も、商業の一棟が雇用数の分だけ勤務先の空きを持つことを確かめる" },
      "処理": [
        "住宅と商業を置いて保存する",
        "同じ人口の値で復元し、時刻を一つ進めて商業を操業させる",
        "商業の勤務先の空きが雇用数10と一致することを確かめる"
      ]
    }
    */
    @Test
    fun saveAndRestoreKeepsJobsPerBuilding() {
        val city = build()
        city.parts.lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 1L, 4)
        city.parts.lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.COMMERCIAL, 0L, 1L, 0)
        val snapshot = WorldSnapshotter().capture(city.parts, employment = city.employment, inventory = city.inventory, education = city.education)

        val restored = CityWorld.restore(
            snapshot = snapshot,
            graph = city.parts.graph,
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
            population = population,
        )
        restored.runner.advanceTo(1L)

        assertEquals(10, restored.employment.vacantJobsAt(BuildingId(2L)))
    }

    /*
    {
      "責務": { "saveAndRestoreKeepsResidentArrivals": "保存して復元した後も、一期間に来る住民が入居し勤務先を得ることを確かめる" },
      "処理": [
        "住宅と商業を置いて保存する",
        "同じ人口の値で復元し、三つの財政の期間を締める",
        "最初に来た住民が住宅に入居し、勤務先を得ていることを確かめる"
      ]
    }
    */
    @Test
    fun saveAndRestoreKeepsResidentArrivals() {
        val city = build()
        city.parts.lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 1L, 4)
        city.parts.lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.COMMERCIAL, 0L, 1L, 0)
        val snapshot = WorldSnapshotter().capture(city.parts, employment = city.employment, inventory = city.inventory, education = city.education)

        val restored = CityWorld.restore(
            snapshot = snapshot,
            graph = city.parts.graph,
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
            population = population,
        )
        restored.runner.advanceTo(3_000L)

        val first = CitizenId(ResidentArrivals.ARRIVAL_BASE)
        assertNotNull(restored.parts.lifecycle.residenceOf(first))
        assertNotNull(restored.employment.workplaceOf(first))
    }
}
