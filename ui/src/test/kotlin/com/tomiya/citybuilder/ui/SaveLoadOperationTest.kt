package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.CityWorld
import com.tomiya.citybuilder.process.CommandResult
import com.tomiya.citybuilder.process.PurchaseQuantities
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.process.TerrainGrid
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/*
{
  "責務": { "SaveLoadOperationTest": "保存・読込の操作解析と OperationRunner の実行経路（接続時・未接続時・拒否時）を検証する" }
}
*/
final class SaveLoadOperationTest {
    /*
    {
      "責務": { "newWorld": "操作テスト用の空の都市を組み立てる" }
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
      "責務": { "parsesSaveAndLoadOperations": "保存・読込の正しい入力を解析し、引数不足や過多を拒否することを確かめる" }
    }
    */
    @Test
    fun parsesSaveAndLoadOperations() {
        assertEquals(ParsedOperation(SaveOperation("slot1")), OperationParser.parse("保存 slot1"))
        assertEquals(ParsedOperation(LoadOperation("slot1")), OperationParser.parse("読込 slot1"))
        assertTrue(OperationParser.parse("保存") is ParseRejected)
        assertTrue(OperationParser.parse("読込") is ParseRejected)
        assertTrue(OperationParser.parse("保存 a b") is ParseRejected)
    }

    /*
    {
      "責務": { "runsConnectedAndDisconnectedHandlers": "コールバック接続時は成功・失敗文言を返し、未接続時は未接続文言を返すことを確かめる" }
    }
    */
    @Test
    fun runsConnectedAndDisconnectedHandlers() {
        val world = newWorld()
        val disconnected = OperationRunner(world)
        assertEquals("保存機能は未接続です", disconnected.run(SaveOperation("city1")))
        assertEquals("読込機能は未接続です", disconnected.run(LoadOperation("city1")))

        val connected = OperationRunner(
            world = world,
            onSave = { name -> if (name == "ok") CommandResult.success() else CommandResult.rejected("書き込み失敗") },
            onLoad = { name -> if (name == "ok") CommandResult.success() else CommandResult.rejected("ファイルなし") },
        )
        assertEquals("保存しました（ok）", connected.run(SaveOperation("ok")))
        assertEquals("できません: 書き込み失敗", connected.run(SaveOperation("ng")))
        assertEquals("読み込みました（ok）", connected.run(LoadOperation("ok")))
        assertEquals("できません: ファイルなし", connected.run(LoadOperation("ng")))
    }
}
