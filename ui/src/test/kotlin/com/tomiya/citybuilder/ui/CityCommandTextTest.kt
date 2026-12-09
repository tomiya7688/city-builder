package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.CityWorld
import com.tomiya.citybuilder.process.GoodCategory
import com.tomiya.citybuilder.process.ProductionRecipe
import com.tomiya.citybuilder.process.PurchaseQuantities
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.process.TerrainGrid
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/*
{
  "責務": { "CityCommandTextTest": "一行の入力が、解析と実行を通して正しい結果の文字になることを確かめる" }
}
*/
final class CityCommandTextTest {
    /*
    {
      "責務": { "newText": "テスト用の入り口を、小さな都市につないで作る" },
      "戻り値": { "text": "入り口" }
    }
    */
    private fun newText(): CityCommandText {
        val city = CityWorld.create(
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
        return CityCommandText(OperationRunner(city))
    }

    /*
    {
      "責務": { "parseFailureReturnsReasonWithoutRunning": "解析できない一行は、実行せずに理由を返す" }
    }
    */
    @Test
    fun parseFailureReturnsReasonWithoutRunning() {
        val message = newText().run("爆破 1")
        assertTrue(message.contains("不明な操作"), message)
    }

    /*
    {
      "責務": { "runsParsedOperation": "解析できた一行は、操作として実行される" }
    }
    */
    @Test
    fun runsParsedOperation() {
        assertTrue(newText().run("時刻 40").startsWith("時刻を 40 ms まで進めました"))
    }
}
