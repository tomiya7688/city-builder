package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.CityWorld
import com.tomiya.citybuilder.process.GoodCategory
import com.tomiya.citybuilder.process.PlotId
import com.tomiya.citybuilder.process.PurchaseQuantities
import com.tomiya.citybuilder.process.ResourceKind
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.process.TerrainGrid
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/*
{
  "責務": { "ResourceTradeCommandsTest": "資源と貿易の CLI/GUI 操作解析と実行結果を検証する" }
}
*/
final class ResourceTradeCommandsTest {
    /*
    {
      "責務": { "newWorld": "検証用の空の CityWorld を返す" }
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
      "責務": { "runsResourceAndTradeCommands": "資源設定・採取および輸出入・来訪の記録が都市状態に反映されることを確かめる" }
    }
    */
    @Test
    fun runsResourceAndTradeCommands() {
        val world = newWorld()
        val runner = OperationRunner(world)

        runner.run((OperationParser.parse("資源 設定 1 鉱石 25") as ParsedOperation).operation)
        val extracted = runner.run((OperationParser.parse("資源 採取 1 鉱石 10") as ParsedOperation).operation)
        assertTrue(extracted.contains("10"), extracted)
        assertEquals(15L, world.resources.reserveOf(PlotId(1L), ResourceKind.ORE))

        runner.run((OperationParser.parse("貿易 輸入 食料 20") as ParsedOperation).operation)
        runner.run((OperationParser.parse("貿易 輸出 食料 35") as ParsedOperation).operation)
        runner.run((OperationParser.parse("貿易 来訪 80") as ParsedOperation).operation)
        assertEquals(15L, world.externalPort.netTrade(GoodCategory.FOOD))
        assertEquals(80L, world.externalPort.totalVisitors())
    }

    /*
    {
      "責務": { "rejectsInvalidResourceAndTradeArgs": "未知の資源・商品・負数を拒否することを確かめる" }
    }
    */
    @Test
    fun rejectsInvalidResourceAndTradeArgs() {
        assertTrue(OperationParser.parse("資源 設定 1 水晶 10") is ParseRejected)
        assertTrue(OperationParser.parse("貿易 輸入 宝石 5") is ParseRejected)
        assertTrue(OperationParser.parse("貿易 来訪 -1") is ParseRejected)
    }
}
