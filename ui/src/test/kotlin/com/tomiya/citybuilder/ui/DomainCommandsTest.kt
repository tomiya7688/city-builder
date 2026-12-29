package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.CityWorld
import com.tomiya.citybuilder.process.PurchaseQuantities
import com.tomiya.citybuilder.process.Season
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.process.TerrainGrid
import com.tomiya.citybuilder.process.WeatherKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/*
{
  "責務": { "DomainCommandsTest": "環境・天候・災害の CLI/GUI 操作解析と実行結果を検証する" }
}
*/
final class DomainCommandsTest {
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
      "責務": { "runsClimateAndDisasterCommands": "天候更新・災害発生・環境表示・災害復旧の連動を確かめる" }
    }
    */
    @Test
    fun runsClimateAndDisasterCommands() {
        val world = newWorld()
        val runner = OperationRunner(world)

        val setClimate = (OperationParser.parse("天候 冬 雪") as ParsedOperation).operation
        runner.run(setClimate)
        assertEquals(Season.WINTER, world.climate.snapshot().season)
        assertEquals(WeatherKind.SNOW, world.climate.snapshot().weather)

        val trigger = (OperationParser.parse("災害 発生 洪水 1 70") as ParsedOperation).operation
        runner.run(trigger)
        assertEquals(1, world.disasters.activeIncidents().size)

        val status = runner.run(ClimateStatusOperation)
        assertTrue(status.contains("災害 1 件"), status)
        assertTrue(status.contains("電力補正 125%"), status)

        val resolve = (OperationParser.parse("災害 復旧 1") as ParsedOperation).operation
        runner.run(resolve)
        assertEquals(0, world.disasters.activeIncidents().size)
        assertTrue(runner.run(resolve).startsWith("できません:"))
    }

    /*
    {
      "責務": { "rejectsInvalidClimateAndDisasterArgs": "未知の季節・天候・災害・範囲外深刻度を拒否することを確かめる" }
    }
    */
    @Test
    fun rejectsInvalidClimateAndDisasterArgs() {
        assertTrue(OperationParser.parse("天候 梅雨 晴") is ParseRejected)
        assertTrue(OperationParser.parse("天候 夏 雷") is ParseRejected)
        assertTrue(OperationParser.parse("災害 発生 噴火 1 50") is ParseRejected)
        assertTrue(OperationParser.parse("災害 発生 地震 1 101") is ParseRejected)
    }
}
