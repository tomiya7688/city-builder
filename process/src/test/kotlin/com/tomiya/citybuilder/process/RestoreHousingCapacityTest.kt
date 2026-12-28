package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.File

/*
{
  "責務": { "RestoreHousingCapacityTest": "保存から戻した都市が、設定の住宅の定員（city.housing.capacity）を引き継ぐことを確かめる" },
  "処理": ["設定の定員を 6 にして都市を作り、保存する", "定員 6 を渡して復元し、復元した都市の定員が 6 であることを確かめる"]
}
*/
final class RestoreHousingCapacityTest {
    /*
    {
      "責務": { "exampleText": "配布の例の設定を読む（テストの基準）" },
      "戻り値": { "text": "例の設定の中身" }
    }
    */
    private fun exampleText(): String =
        File("../config/city-builder.balance.example").readText(Charsets.UTF_8)

    /*
    {
      "責務": { "restoreCarriesConfiguredHousingCapacity": "設定の定員 6 で作って保存した都市を、定員 6 で復元すると定員が 6 のまま戻る" },
      "処理": [
        "例の設定の city.housing.capacity=4 を 6 に置き換えて CityBalance を作る",
        "newWorld で都市を作り、保存する",
        "設定の値を渡して保存から復元する",
        "復元した都市の housingCapacity が 6 であることを確かめる"
      ]
    }
    */
    @Test
    fun restoreCarriesConfiguredHousingCapacity() {
        val text = exampleText().replace("city.housing.capacity=4", "city.housing.capacity=6")
        val balance = CityBalanceReader.parse(text)
        val world = balance.newWorld(SimulationClock())

        val snapshot = WorldSnapshotter().capture(world.parts, inventory = world.inventory, education = world.education)
        val restored = CityWorld.restore(
            snapshot = snapshot,
            graph = world.parts.graph,
            recipes = balance.economy.recipes,
            productionSlotUnits = balance.economy.productionSlotUnits,
            purchaseQuantities = balance.economy.purchaseQuantities,
            storeSlotUnits = balance.economy.storeSlotUnits,
            economyPeriodMs = balance.economy.periodMs,
            fiscalPeriodMs = balance.fiscalPeriodMs,
            taxPerResident = balance.taxPerResident,
            businessTaxPerBuilding = balance.businessTaxPerBuilding,
            upkeepPerBuilding = balance.upkeepPerBuilding,
            buildCost = balance.buildCost,
            notificationCapacity = balance.notificationCapacity,
            population = PopulationRules(jobsPerBuilding = balance.jobsPerBuilding, arrivalsPerPeriod = balance.arrivalsPerPeriod),
            housingCapacity = balance.housingCapacity,
        )

        assertEquals(6, restored.housingCapacity)
    }
}
