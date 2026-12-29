package com.tomiya.citybuilder.integration

import com.tomiya.citybuilder.data.SaveFileStore
import com.tomiya.citybuilder.process.BuildingId
import com.tomiya.citybuilder.process.CityWorld
import com.tomiya.citybuilder.process.PopulationRules
import com.tomiya.citybuilder.process.PublicServiceKind
import com.tomiya.citybuilder.process.PurchaseQuantities
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.process.TerrainGrid
import com.tomiya.citybuilder.process.TrafficGraph
import com.tomiya.citybuilder.process.UtilityKind
import com.tomiya.citybuilder.process.UtilityLevel
import com.tomiya.citybuilder.process.WorldSnapshotter
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

/*
{
  "責務": { "CityUtilitiesServicesSaveFileIntegrationTest": "CityWorld から SaveFileStore（実ファイル・CRC・読み戻し検証）を経由した復元で、インフラと公共サービスが完全に保存・復元されることを検証する" }
}
*/
final class CityUtilitiesServicesSaveFileIntegrationTest {
    /*
    {
      "責務": { "saveAndLoadFilePreservesUtilitiesAndServices": "SaveFileStore による保存・読込で電力/上水/下水と公共サービスが一致することを確かめる" }
    }
    */
    @Test
    fun saveAndLoadFilePreservesUtilitiesAndServices(@TempDir tempDir: Path) {
        val world = CityWorld.create(
            clock = SimulationClock(0L),
            terrain = TerrainGrid(6, 6, emptySet()),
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
        val plant = BuildingId(1L)
        val house = BuildingId(2L)
        world.utilities.network(UtilityKind.POWER).setSupply(plant, 50L)
        world.utilities.network(UtilityKind.POWER).setDemand(house, 15L)
        world.utilities.network(UtilityKind.POWER).connect(plant, house)
        world.services.setFacilityCapacity(PublicServiceKind.POLICE, BuildingId(3L), 40L)
        world.services.setDemand(PublicServiceKind.POLICE, 12L)

        val snapshotter = WorldSnapshotter()
        val store = SaveFileStore(tempDir)
        val snapshot = snapshotter.capture(world.parts, utilities = world.utilities, services = world.services)
        store.save("slot_e2e", snapshot, "test-world")

        val loaded = store.load("slot_e2e")
        val restored = CityWorld.restore(
            snapshot = loaded,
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
        assertEquals(50L, restored.utilities.summary(UtilityKind.POWER).totalSupply)
        assertEquals(40L, restored.services.status(PublicServiceKind.POLICE).totalCapacity)
        assertEquals(12L, restored.services.status(PublicServiceKind.POLICE).totalDemand)
    }
}
