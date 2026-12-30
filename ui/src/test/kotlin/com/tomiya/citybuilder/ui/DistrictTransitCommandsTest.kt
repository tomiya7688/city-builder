package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.BuildingId
import com.tomiya.citybuilder.process.CityWorld
import com.tomiya.citybuilder.process.DistrictId
import com.tomiya.citybuilder.process.PurchaseQuantities
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.process.TerrainGrid
import com.tomiya.citybuilder.process.TransitLineId
import com.tomiya.citybuilder.process.TransitStopId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/*
{
  "責務": { "DistrictTransitCommandsTest": "地区政策・建物割当・公共交通路線登録の CLI/GUI 操作を検証する" }
}
*/
final class DistrictTransitCommandsTest {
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
      "責務": { "runsDistrictAndTransitCommands": "地区政策・割当と路線登録が都市状態に反映されることを確かめる" }
    }
    */
    @Test
    fun runsDistrictAndTransitCommands() {
        val world = newWorld()
        val runner = OperationRunner(world)

        runner.run((OperationParser.parse("地区 政策 1 -3 1 1") as ParsedOperation).operation)
        runner.run((OperationParser.parse("地区 割当 10 1") as ParsedOperation).operation)
        val policy = world.districts.policyForBuilding(BuildingId(10L))
        assertEquals(DistrictId(1L), world.districts.districtOf(BuildingId(10L)))
        assertEquals(-3, policy?.taxAdjustmentPercent)
        assertTrue(policy?.ecoFriendly == true)

        runner.run((OperationParser.parse("交通 路線 1 バス 40 1,2,3") as ParsedOperation).operation)
        assertEquals(listOf(TransitLineId(1L)), world.transit.linesServing(TransitStopId(2L)))
    }

    /*
    {
      "責務": { "rejectsInvalidDistrictAndTransitArgs": "不正なフラグ・未登録地区・重複停留所を拒否することを確かめる" }
    }
    */
    @Test
    fun rejectsInvalidDistrictAndTransitArgs() {
        val world = newWorld()
        val runner = OperationRunner(world)
        assertTrue(OperationParser.parse("地区 政策 1 0 2 0") is ParseRejected)
        assertTrue(OperationParser.parse("交通 路線 1 バス 40 1,1") is ParseRejected)
        assertTrue(OperationParser.parse("交通 路線 1 船 40 1,2") is ParseRejected)

        val badAssign = (OperationParser.parse("地区 割当 1 99") as ParsedOperation).operation
        assertTrue(runner.run(badAssign).startsWith("できません:"))
    }
}
