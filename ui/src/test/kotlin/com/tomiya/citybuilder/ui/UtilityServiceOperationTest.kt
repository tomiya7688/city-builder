package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.BuildingId
import com.tomiya.citybuilder.process.CityWorld
import com.tomiya.citybuilder.process.PublicServiceKind
import com.tomiya.citybuilder.process.PurchaseQuantities
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.process.TerrainGrid
import com.tomiya.citybuilder.process.UtilityKind
import com.tomiya.citybuilder.process.UtilityLevel
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/*
{
  "責務": { "UtilityServiceOperationTest": "インフラ・公共サービスの操作解析と実行結果を検証する" }
}
*/
final class UtilityServiceOperationTest {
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
      "責務": { "parsesAndRunsUtilityAndServiceCommands": "インフラと公共サービスの供給・需要・接続・能力設定が都市状態に反映されることを確かめる" }
    }
    */
    @Test
    fun parsesAndRunsUtilityAndServiceCommands() {
        val world = newWorld()
        val runner = OperationRunner(world)
        val commands = listOf(
            "インフラ 供給 電力 1 40",
            "インフラ 需要 電力 2 15",
            "インフラ 接続 電力 1 2",
            "公共 能力 医療 3 25",
            "公共 需要 医療 10",
        )
        for (line in commands) {
            val parsed = OperationParser.parse(line)
            assertTrue(parsed is ParsedOperation, "解析に失敗: $line")
            runner.run((parsed as ParsedOperation).operation)
        }
        assertEquals(UtilityLevel.AVAILABLE, world.utilities.network(UtilityKind.POWER).statusOf(BuildingId(2L)).level)
        assertEquals(25L, world.services.status(PublicServiceKind.HEALTH).totalCapacity)
        assertEquals(10L, world.services.status(PublicServiceKind.HEALTH).totalDemand)
    }

    /*
    {
      "責務": { "rejectsInvalidCommandsAndSelfConnect": "不正な引数・未知種別・同一建物接続を拒否することを確かめる" }
    }
    */
    @Test
    fun rejectsInvalidCommandsAndSelfConnect() {
        val world = newWorld()
        val runner = OperationRunner(world)
        assertTrue(OperationParser.parse("インフラ 供給 ガス 1 10") is ParseRejected)
        assertTrue(OperationParser.parse("公共 能力 公園 1 10") is ParseRejected)
        val selfConnect = (OperationParser.parse("インフラ 接続 電力 1 1") as ParsedOperation).operation
        assertTrue(runner.run(selfConnect).startsWith("できません:"))
    }
}
