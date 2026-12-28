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
  "責務": { "ViewCommandQueueTest": "視点の命令のキューが、出された順に溜まり、取り出すと空になること、操作の入り口から溜まることを確かめる" },
  "補足": ["都市は Process の create で、テスト用の小さな値で組み立てる"]
}
*/
final class ViewCommandQueueTest {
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
      "責務": { "offerThenDrainReturnsCommandsInOrder": "溜めた命令が、出された順に全部取り出せる" }
    }
    */
    @Test
    fun offerThenDrainReturnsCommandsInOrder() {
        val queue = ViewCommandQueue()
        queue.offer(ViewRotate(15.0))
        queue.offer(ViewZoom(1.2))
        queue.offer(ViewReset)
        assertEquals(listOf(ViewRotate(15.0), ViewZoom(1.2), ViewReset), queue.drain())
    }

    /*
    {
      "責務": { "drainClearsQueue": "取り出した後のキューは空で、次の取り出しは何も返さない" }
    }
    */
    @Test
    fun drainClearsQueue() {
        val queue = ViewCommandQueue()
        queue.offer(ViewTilt(-10.0))
        assertEquals(listOf(ViewTilt(-10.0)), queue.drain())
        assertTrue(queue.drain().isEmpty())
    }

    /*
    {
      "責務": { "operationRunnerOffersViewCommands": "OperationRunner に queue を渡すと、視点の操作の命令が溜まり、文字は従来どおり返る" }
    }
    */
    @Test
    fun operationRunnerOffersViewCommands() {
        val queue = ViewCommandQueue()
        val runner = OperationRunner(newCity(), viewQueue = queue)
        val message = runner.run(ViewOperation(ViewZoom(1.2)))
        assertEquals(listOf<ViewCommand>(ViewZoom(1.2)), queue.drain())
        assertTrue(message.contains("1.2"))
    }
}
