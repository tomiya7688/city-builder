package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.ServiceDemandRecord
import com.tomiya.citybuilder.shared.ServiceFacilityRecord
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

/*
{
  "責務": { "CityServicesRoundTripTest": "CityWorld と WorldSnapshotter における公共サービスの保存・復元・不正値拒否を検証する" }
}
*/
final class CityServicesRoundTripTest {
    /*
    {
      "責務": { "newWorld": "検証用の空の CityWorld を組み立てる" }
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
      "責務": { "captureAndRestorePreservesServices": "保存と復元で公共サービスの施設能力・需要・不足量が一致することを確かめる" }
    }
    */
    @Test
    fun captureAndRestorePreservesServices() {
        val world = newWorld()
        world.services.setFacilityCapacity(PublicServiceKind.HEALTH, BuildingId(1L), 30L)
        world.services.setDemand(PublicServiceKind.HEALTH, 12L)
        world.services.setFacilityCapacity(PublicServiceKind.FIRE, BuildingId(2L), 10L)
        world.services.setDemand(PublicServiceKind.FIRE, 18L)

        val snapshotter = WorldSnapshotter()
        val snapshot = snapshotter.capture(world.parts, utilities = world.utilities, services = world.services)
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

        assertEquals(30L, restored.services.status(PublicServiceKind.HEALTH).totalCapacity)
        assertEquals(12L, restored.services.status(PublicServiceKind.HEALTH).totalDemand)
        assertEquals(UtilityLevel.AVAILABLE, restored.services.status(PublicServiceKind.HEALTH).level)
        assertEquals(8L, restored.services.status(PublicServiceKind.FIRE).deficit)
        assertEquals(UtilityLevel.LIMITED, restored.services.status(PublicServiceKind.FIRE).level)
    }

    /*
    {
      "責務": { "restoreRejectsInvalidServiceRecords": "未知のサービス種類・重複施設・重複需要を拒否することを確かめる" }
    }
    */
    @Test
    fun restoreRejectsInvalidServiceRecords() {
        val world = newWorld()
        val snapshotter = WorldSnapshotter()
        val base = snapshotter.capture(world.parts, services = world.services)

        val unknownFacility = base.copy(serviceFacilities = listOf(ServiceFacilityRecord(99, 1L, 10L)))
        assertThrows(IllegalArgumentException::class.java) { snapshotter.restoreServices(unknownFacility) }

        val duplicateFacility = base.copy(
            serviceFacilities = listOf(
                ServiceFacilityRecord(PublicServiceKind.POLICE.ordinal, 1L, 10L),
                ServiceFacilityRecord(PublicServiceKind.POLICE.ordinal, 1L, 20L),
            ),
        )
        assertThrows(IllegalArgumentException::class.java) { snapshotter.restoreServices(duplicateFacility) }

        val duplicateDemand = base.copy(
            serviceDemands = listOf(
                ServiceDemandRecord(PublicServiceKind.WASTE.ordinal, 5L),
                ServiceDemandRecord(PublicServiceKind.WASTE.ordinal, 10L),
            ),
        )
        assertThrows(IllegalArgumentException::class.java) { snapshotter.restoreServices(duplicateDemand) }
    }
}
