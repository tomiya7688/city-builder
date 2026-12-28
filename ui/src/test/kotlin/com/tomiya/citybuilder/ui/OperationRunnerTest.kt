package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.BuildingId
import com.tomiya.citybuilder.process.CellPos
import com.tomiya.citybuilder.process.CityWorld
import com.tomiya.citybuilder.process.GoodCategory
import com.tomiya.citybuilder.process.PlotId
import com.tomiya.citybuilder.process.PlotRect
import com.tomiya.citybuilder.process.ProductionRecipe
import com.tomiya.citybuilder.process.PurchaseQuantities
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.process.TerrainGrid
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/*
{
  "責務": { "OperationRunnerTest": "解析された操作が Process の操作へつながり、成否と状態の文字が正しいことを確かめる" },
  "補足": ["都市は Process の create で、テスト用の小さな値で組み立てる"]
}
*/
final class OperationRunnerTest {
    /*
    {
      "責務": { "newCity": "テスト用の都市を作る（建設費0、経済と財政の期間は短く）" },
      "戻り値": { "city": "組み立てた都市" }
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
      "責務": { "roadThenPlotSucceeds": "道路と区画の操作が成功の文字を返し、都市の区画に反映される" }
    }
    */
    @Test
    fun roadThenPlotSucceeds() {
        val city = newCity()
        val runner = OperationRunner(city)
        assertEquals("道路を引きました", runner.run(RoadOperation(CellPos(0, 5), CellPos(20, 5))))
        val plot = runner.run(PlotOperation(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2)))
        assertEquals("区画を置きました（1）", plot)
    }

    /*
    {
      "責務": { "rejectedOperationReportsReason": "拒否された操作は、理由つきの文字を返す" }
    }
    */
    @Test
    fun rejectedOperationReportsReason() {
        val runner = OperationRunner(newCity())
        val message = runner.run(DemolishOperation(BuildingId(99L)))
        assertTrue(message.startsWith("できません: "), message)
    }

    /*
    {
      "責務": { "advanceRefusesToGoBack": "時刻を現在より前へ戻す指定は拒否する" }
    }
    */
    @Test
    fun advanceRefusesToGoBack() {
        val city = newCity()
        val runner = OperationRunner(city)
        runner.run(AdvanceOperation(50L))
        val message = runner.run(AdvanceOperation(10L))
        assertTrue(message.startsWith("時刻は現在"), message)
        assertEquals(50L, city.parts.clock.tick)
    }

    /*
    {
      "責務": { "advanceMovesClock": "時刻を指定の時刻まで進め、状態の文字に反映される" }
    }
    */
    @Test
    fun advanceMovesClock() {
        val city = newCity()
        val runner = OperationRunner(city)
        val message = runner.run(AdvanceOperation(100L))
        assertTrue(message.startsWith("時刻を 100 ms まで進めました"), message)
        assertTrue(runner.run(StatusOperation).contains("時刻: 100 ms"))
    }

    /*
    {
      "責務": { "advanceRefusesHugeJump": "一回の時刻の指定が上限を超えると、進めずに理由を返す" }
    }
    */
    @Test
    fun advanceRefusesHugeJump() {
        val city = newCity()
        val message = OperationRunner(city).run(AdvanceOperation(Long.MAX_VALUE))
        assertTrue(message.startsWith("一度に進められるのは"), message)
        assertEquals(0L, city.parts.clock.tick)
    }

    /*
    {
      "責務": { "economyListsEveryGood": "経済の表示は商品ごとに一行ずつ出す" }
    }
    */
    @Test
    fun economyListsEveryGood() {
        val lines = OperationRunner(newCity()).run(EconomyOperation).lines()
        assertEquals(GoodCategory.entries.size, lines.size)
        assertTrue(lines.first().startsWith("食料: 在庫 0 / 輸送中 0"), lines.first())
    }

    /*
    {
      "責務": { "statusCountsEveryUse": "状態の表示は用途ごとの操業中の数を含む" }
    }
    */
    @Test
    fun statusCountsEveryUse() {
        val status = OperationRunner(newCity()).run(StatusOperation)
        assertTrue(status.contains("操業中の建物:"), status)
        assertTrue(status.contains("住宅 0"), status)
        assertTrue(status.contains("オフィス 0"), status)
        assertTrue(status.contains("学校 0"), status)
        // 40 桁で折り返されないよう、どの行も 40 文字以下
        assertTrue(status.lines().all { it.length <= 40 }, status)
    }

    /*
    {
      "責務": { "helpListsEveryOperation": "ヘルプは主要な操作の書き方を含む" }
    }
    */
    @Test
    fun helpListsEveryOperation() {
        val help = OperationRunner(newCity()).run(HelpOperation)
        for (word in listOf("道路", "区画", "用途", "建設", "撤去", "経済", "時刻", "状態")) {
            assertTrue(help.contains(word), "ヘルプに $word がありません")
        }
    }

    /*
    {
      "責務": { "helpListsViewCommands": "ヘルプは視点の四つの命令の書き方を含む" },
      "処理": ["ヘルプの文に、視点 回転・傾き・ズーム・戻すの書き方が載っているかを確かめる"]
    }
    */
    @Test
    fun helpListsViewCommands() {
        val help = OperationRunner(newCity()).run(HelpOperation)
        for (usage in listOf("視点 回転 <度>", "視点 傾き <度>", "視点 ズーム <倍率>", "視点 戻す")) {
            assertTrue(help.contains(usage), "ヘルプに「$usage」がありません: $help")
        }
    }
}
