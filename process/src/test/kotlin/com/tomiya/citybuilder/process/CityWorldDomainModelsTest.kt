package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test

/*
{
  "責務": { "CityWorldDomainModelsTest": "CityWorld に統合された Phase 2/3 各モデルが初期状態で利用でき、相互に独立して動作することを確かめる" }
}
*/
final class CityWorldDomainModelsTest {
    /*
    {
      "責務": { "exposesAllIntegratedDomainModels": "CityWorld から各モデルへアクセスして基本操作できることを確かめる" }
    }
    */
    @Test
    fun exposesAllIntegratedDomainModels() {
        val world = CityWorld.create(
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
        assertNotNull(world.utilities)
        assertNotNull(world.services)
        assertNotNull(world.transit)
        assertNotNull(world.environment)
        assertNotNull(world.districts)
        assertNotNull(world.climate)
        assertNotNull(world.disasters)
        assertNotNull(world.resources)
        assertNotNull(world.externalPort)

        world.resources.setReserve(PlotId(1L), ResourceKind.FOREST, 20L)
        assertEquals(20L, world.resources.reserveOf(PlotId(1L), ResourceKind.FOREST))
        world.externalPort.recordVisitors(5L)
        assertEquals(5L, world.externalPort.totalVisitors())
    }
}
