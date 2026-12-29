package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.BuildingId
import com.tomiya.citybuilder.process.CityUtilities
import com.tomiya.citybuilder.process.CityWorld
import com.tomiya.citybuilder.process.DemandReport
import com.tomiya.citybuilder.process.PurchaseQuantities
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.process.TerrainGrid
import com.tomiya.citybuilder.process.UtilityKind
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/*
{
  "責務": { "CityStatisticsUtilitiesTest": "CityStatisticsView のインフラ集計行の出力と省略時互換を検証する" }
}
*/
final class CityStatisticsUtilitiesTest {
    /*
    {
      "責務": { "newWorld": "統計表示テスト用の空の都市を返す" }
    }
    */
    private fun newWorld(): CityWorld = CityWorld.create(
        clock = SimulationClock(0L),
        terrain = TerrainGrid(4, 4, emptySet()),
        recipes = emptyList(),
        productionSlotUnits = 10L,
        purchaseQuantities = PurchaseQuantities.defaults(),
        storeSlotUnits = 10L,
        economyPeriodMs = 1000L,
        fiscalPeriodMs = 1000L,
        taxPerResident = 10L,
        businessTaxPerBuilding = 10L,
        buildCost = 10L,
        notificationCapacity = 10,
    )

    /*
    {
      "責務": { "rendersUtilityLinesWhenProvidedAndOmitsWhenNull": "utilities を渡した時は電力・上水・下水の行を出し、省略時は出さないことを確かめる" }
    }
    */
    @Test
    fun rendersUtilityLinesWhenProvidedAndOmitsWhenNull() {
        val world = newWorld()
        val demand = DemandReport(world.parts.lifecycle, 2)
        val withoutUtilities = CityStatisticsView(
            lifecycle = world.parts.lifecycle,
            households = world.parts.households,
            demand = demand,
            treasury = world.parts.treasury,
        ).render()
        assertFalse(withoutUtilities.contains("インフラ:"))

        val utilities = CityUtilities()
        utilities.network(UtilityKind.POWER).setSupply(BuildingId(1L), 20L)
        utilities.network(UtilityKind.POWER).setDemand(BuildingId(2L), 10L)
        utilities.network(UtilityKind.POWER).connect(BuildingId(1L), BuildingId(2L))
        utilities.network(UtilityKind.WATER).setDemand(BuildingId(3L), 5L)

        val withUtilities = CityStatisticsView(
            lifecycle = world.parts.lifecycle,
            households = world.parts.households,
            demand = demand,
            treasury = world.parts.treasury,
            utilities = utilities,
            services = world.services,
        ).render()
        assertTrue(withUtilities.contains("インフラ: 電20/10 水0/5 下0/0"))
        assertTrue(withUtilities.contains("公共: 医0/0 警0/0 消0/0 ご0/0"))
    }
}
