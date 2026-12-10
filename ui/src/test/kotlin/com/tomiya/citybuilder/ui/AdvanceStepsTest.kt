package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.CityWorld
import com.tomiya.citybuilder.process.GoodCategory
import com.tomiya.citybuilder.process.ProductionRecipe
import com.tomiya.citybuilder.process.PurchaseQuantities
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.process.TerrainGrid
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/*
{
  "責務": { "AdvanceStepsTest": "時刻 <歩数>歩 が、一歩の長さ（設定の simulation.step_ms）で時刻を進めることを確かめる" },
  "補足": ["一歩の長さは 500 ミリ秒として、設定の値が使われることを確かめる"]
}
*/
/*
{
  "責務": {
    "AdvanceStepsTest": "時刻の歩数の指定を解析し、一歩の長さで時刻に直して進むことを確かめる"
  }
}
*/
final class AdvanceStepsTest {

    /*
    {
      "責務": { "newCity": "テスト用の都市を作る（時刻の操作だけを確かめるため、経済の値は 0 に近いものにする）" },
      "戻り値": { "world": "新しい都市" }
    }
    */
    private fun newCity(): CityWorld = CityWorld.create(
        clock = SimulationClock(),
        terrain = TerrainGrid(30, 20, emptySet()),
        recipes = listOf(ProductionRecipe(GoodCategory.INDUSTRIAL_MATERIAL, GoodCategory.DAILY_GOODS, 2L)),
        productionSlotUnits = 3L,
        purchaseQuantities = PurchaseQuantities(GoodCategory.entries.associateWith { 1L }),
        storeSlotUnits = 4L,
        economyPeriodMs = 10L,
        fiscalPeriodMs = 1_000L,
        taxPerResident = 0L,
        businessTaxPerBuilding = 0L,
        buildCost = 0L,
        notificationCapacity = 10,
    )

    /*
    {
      "責務": {
        "parsesStepsAndRejectsZeroAndNonNumbers": "歩数を解析し、0 と数でない値を拒否することを確かめる"
      }
    }
    */
    @Test
    fun `歩数は解析されて、0歩と数でない歩数は拒否される`() {
        assertEquals(2L, (OperationParser.parse("時刻 2歩") as ParsedOperation).operation.let { (it as AdvanceStepsOperation).steps })
        assertTrue(OperationParser.parse("時刻 0歩") is ParseRejected)
        assertTrue(OperationParser.parse("時刻 x歩") is ParseRejected)
    }

    /*
    {
      "責務": {
        "advancesByStepLength": "歩数を一歩の長さで時刻に直して進むことを確かめる"
      }
    }
    */
    @Test
    fun `歩数は一歩の長さで時刻に直して進む`() {
        val city = newCity()
        val message = OperationRunner(city, stepMillis = 500L).run(AdvanceStepsOperation(2L))
        assertEquals(1_000L, city.parts.clock.tick)
        assertTrue(message.contains("1000 ms"), message)
    }

    /*
    {
      "責務": {
        "rejectsStepsAboveLimitWithoutMoving": "上限を超える歩数は拒否し、時刻を変えないことを確かめる"
      }
    }
    */
    @Test
    fun `一度に進められる上限を超える歩数は拒否し、時刻は変えない`() {
        val city = newCity()
        val message = OperationRunner(city, stepMillis = 1_000L).run(AdvanceStepsOperation(1_000_000_000L))
        assertTrue(message.startsWith("一度に進められるのは"), message)
        assertEquals(0L, city.parts.clock.tick)
    }
}
