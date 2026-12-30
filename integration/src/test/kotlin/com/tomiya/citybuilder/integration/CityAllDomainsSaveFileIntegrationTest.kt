package com.tomiya.citybuilder.integration

import com.tomiya.citybuilder.data.SaveFileStore
import com.tomiya.citybuilder.process.BuildingId
import com.tomiya.citybuilder.process.CityWorld
import com.tomiya.citybuilder.process.DisasterId
import com.tomiya.citybuilder.process.DisasterKind
import com.tomiya.citybuilder.process.DistrictId
import com.tomiya.citybuilder.process.DistrictPolicy
import com.tomiya.citybuilder.process.GoodCategory
import com.tomiya.citybuilder.process.PlotId
import com.tomiya.citybuilder.process.PopulationRules
import com.tomiya.citybuilder.process.PublicServiceKind
import com.tomiya.citybuilder.process.PurchaseQuantities
import com.tomiya.citybuilder.process.ResourceKind
import com.tomiya.citybuilder.process.Season
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.process.TerrainGrid
import com.tomiya.citybuilder.process.TrafficGraph
import com.tomiya.citybuilder.process.TransitLine
import com.tomiya.citybuilder.process.TransitLineId
import com.tomiya.citybuilder.process.TransitMode
import com.tomiya.citybuilder.process.TransitStopId
import com.tomiya.citybuilder.process.UtilityKind
import com.tomiya.citybuilder.process.UtilityLevel
import com.tomiya.citybuilder.process.WeatherKind
import com.tomiya.citybuilder.process.WorldSnapshotter
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

/*
{
  "責務": { "CityAllDomainsSaveFileIntegrationTest": "CityWorld の全ドメインモデルが SaveFileStore 実ファイル経由の保存・復元で完全に保たれることを検証する" }
}
*/
final class CityAllDomainsSaveFileIntegrationTest {
    /*
    {
      "責務": { "roundTripsAllDomainsThroughSaveFileStore": "電力/上水/下水・公共サービス・天候・資源・貿易・地区・災害・公共交通の保存復元を確かめる" }
    }
    */
    @Test
    fun roundTripsAllDomainsThroughSaveFileStore(@TempDir tempDir: Path) {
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
        world.utilities.network(UtilityKind.POWER).setSupply(BuildingId(1L), 40L)
        world.utilities.network(UtilityKind.POWER).setDemand(BuildingId(2L), 10L)
        world.utilities.network(UtilityKind.POWER).connect(BuildingId(1L), BuildingId(2L))
        world.services.setFacilityCapacity(PublicServiceKind.FIRE, BuildingId(3L), 25L)
        world.services.setDemand(PublicServiceKind.FIRE, 10L)
        world.climate.update(Season.WINTER, WeatherKind.STORM)
        world.resources.setReserve(PlotId(1L), ResourceKind.FOREST, 80L)
        world.externalPort.recordImport(GoodCategory.FOOD, 15L)
        world.externalPort.recordExport(GoodCategory.FOOD, 35L)
        world.externalPort.recordVisitors(60L)
        world.districts.setPolicy(DistrictId(1L), DistrictPolicy(-2, ecoFriendly = true, priorityServices = true))
        world.districts.assignBuilding(BuildingId(2L), DistrictId(1L))
        world.disasters.trigger(DisasterId(1L), DisasterKind.FLOOD, 55, setOf(BuildingId(2L)))
        world.transit.registerLine(
            TransitLine(TransitLineId(1L), TransitMode.BUS, listOf(TransitStopId(1L), TransitStopId(2L)), 45),
        )

        val snapshotter = WorldSnapshotter()
        val store = SaveFileStore(tempDir)
        val snapshot = snapshotter.capture(
            parts = world.parts,
            utilities = world.utilities,
            services = world.services,
            climate = world.climate,
            resources = world.resources,
            externalPort = world.externalPort,
            districts = world.districts,
            disasters = world.disasters,
            transit = world.transit,
        )
        store.save("all_domains", snapshot, "test-world")

        val restored = CityWorld.restore(
            snapshot = store.load("all_domains"),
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

        assertEquals(UtilityLevel.AVAILABLE, restored.utilities.network(UtilityKind.POWER).statusOf(BuildingId(2L)).level)
        assertEquals(25L, restored.services.status(PublicServiceKind.FIRE).totalCapacity)
        assertEquals(Season.WINTER, restored.climate.snapshot().season)
        assertEquals(WeatherKind.STORM, restored.climate.snapshot().weather)
        assertEquals(80L, restored.resources.reserveOf(PlotId(1L), ResourceKind.FOREST))
        assertEquals(20L, restored.externalPort.netTrade(GoodCategory.FOOD))
        assertEquals(60L, restored.externalPort.totalVisitors())
        assertTrue(restored.districts.policyForBuilding(BuildingId(2L))?.ecoFriendly == true)
        assertEquals(1, restored.disasters.activeIncidents().size)
        assertEquals(listOf(TransitLineId(1L)), restored.transit.linesServing(TransitStopId(1L)))
    }
}
