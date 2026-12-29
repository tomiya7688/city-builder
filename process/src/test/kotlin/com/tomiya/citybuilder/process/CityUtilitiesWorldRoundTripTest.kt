package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.UtilityEdgeRecord
import com.tomiya.citybuilder.shared.UtilityNodeRecord
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

/*
{
  "責務": { "CityUtilitiesWorldRoundTripTest": "CityWorld と WorldSnapshotter におけるインフラ接続網の保存・復元・不正入力拒否を検証する" }
}
*/
final class CityUtilitiesWorldRoundTripTest {
    /*
    {
      "責務": { "newWorld": "検証用の空の CityWorld を組み立てる" },
      "戻り値": { "CityWorld": "空の都市" }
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
      "責務": { "captureAndRestorePreservesAllUtilityNetworks": "保存と復元で電力・上水・下水の供給・需要・接続辺・供給レベルが一致することを確かめる" }
    }
    */
    @Test
    fun captureAndRestorePreservesAllUtilityNetworks() {
        val world = newWorld()
        val plant = BuildingId(1L)
        val house = BuildingId(2L)
        val detached = BuildingId(3L)

        world.utilities.network(UtilityKind.POWER).setSupply(plant, 30L)
        world.utilities.network(UtilityKind.POWER).setDemand(house, 10L)
        world.utilities.network(UtilityKind.POWER).connect(plant, house)
        world.utilities.network(UtilityKind.WATER).setDemand(detached, 5L)
        world.utilities.network(UtilityKind.SEWAGE).setSupply(plant, 8L)
        world.utilities.network(UtilityKind.SEWAGE).setDemand(house, 12L)
        world.utilities.network(UtilityKind.SEWAGE).connect(plant, house)

        val snapshotter = WorldSnapshotter()
        val snapshot = snapshotter.capture(world.parts, utilities = world.utilities)
        val restored = CityWorld.restore(
            snapshot = snapshot,
            graph = TrafficGraph.create(emptyList(), emptyList(), emptySet()),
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
            population = PopulationRules(),
        )

        assertEquals(UtilityLevel.AVAILABLE, restored.utilities.network(UtilityKind.POWER).statusOf(house).level)
        assertEquals(UtilityLevel.UNAVAILABLE, restored.utilities.network(UtilityKind.WATER).statusOf(detached).level)
        assertEquals(UtilityLevel.LIMITED, restored.utilities.network(UtilityKind.SEWAGE).statusOf(house).level)
        assertEquals(4L, restored.utilities.summary(UtilityKind.SEWAGE).totalDeficit)
    }

    /*
    {
      "責務": { "restoreRejectsInvalidUtilityRecords": "未知のインフラ種類・重複ノード・自己ループを含む保存を拒否することを確かめる" }
    }
    */
    @Test
    fun restoreRejectsInvalidUtilityRecords() {
        val world = newWorld()
        val snapshotter = WorldSnapshotter()
        val base = snapshotter.capture(world.parts, utilities = world.utilities)

        val unknownKind = base.copy(utilityNodes = listOf(UtilityNodeRecord(99, 1L, 0L, 1L)))
        assertThrows(IllegalArgumentException::class.java) { snapshotter.restoreUtilities(unknownKind) }

        val duplicateNode = base.copy(
            utilityNodes = listOf(
                UtilityNodeRecord(UtilityKind.POWER.ordinal, 1L, 10L, 0L),
                UtilityNodeRecord(UtilityKind.POWER.ordinal, 1L, 20L, 0L),
            ),
        )
        assertThrows(IllegalArgumentException::class.java) { snapshotter.restoreUtilities(duplicateNode) }

        val selfLoop = base.copy(utilityEdges = listOf(UtilityEdgeRecord(UtilityKind.WATER.ordinal, 2L, 2L)))
        assertThrows(IllegalArgumentException::class.java) { snapshotter.restoreUtilities(selfLoop) }
    }
}
