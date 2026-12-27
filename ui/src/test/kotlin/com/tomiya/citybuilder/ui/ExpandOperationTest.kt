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
import com.tomiya.citybuilder.process.ZoneUse
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/*
{
  "責務": { "ExpandOperationTest": "増設の操作が OperationRunner から CityCommands.expandBuilding へつながり、成否の文字が正しいことを確かめる" },
  "補足": ["都市は OperationRunnerTest と同じ小さな値で組み立てる", "上限の判定は CityCommands の試験が行うため、ここでは経路と文字だけを見る"]
}
*/
final class ExpandOperationTest {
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
      "責務": { "expandSucceedsAfterRoadAndZone": "道路と区画と用途を置いた後、増設は建設の開始の文字を返す" }
    }
    */
    @Test
    fun expandSucceedsAfterRoadAndZone() {
        val city = newCity()
        val runner = OperationRunner(city)
        runner.run(RoadOperation(CellPos(0, 5), CellPos(20, 5)))
        runner.run(PlotOperation(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2)))
        runner.run(ZoneOperation(PlotId(1L), ZoneUse.RESIDENTIAL))
        val message = runner.run(ExpandOperation(BuildingId(7L), PlotId(1L), ZoneUse.RESIDENTIAL, 100L, 4))
        assertEquals("増設を始めました（建物 7）", message)
    }

    /*
    {
      "責務": { "expandRejectsSchoolWithReason": "学校の増設は拒否され、理由つきの文字を返す（CityCommands の判定が経路で届く）" }
    }
    */
    @Test
    fun expandRejectsSchoolWithReason() {
        val city = newCity()
        val runner = OperationRunner(city)
        runner.run(RoadOperation(CellPos(0, 5), CellPos(20, 5)))
        runner.run(PlotOperation(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2)))
        runner.run(ZoneOperation(PlotId(1L), ZoneUse.SCHOOL))
        val message = runner.run(ExpandOperation(BuildingId(7L), PlotId(1L), ZoneUse.SCHOOL, 100L, 4))
        assertTrue(message.startsWith("できません: "), message)
    }
}
