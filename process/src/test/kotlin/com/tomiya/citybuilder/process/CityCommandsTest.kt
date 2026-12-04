package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 建設の操作が、成功と理由つきの拒否を返し、拒否では何も変えないことを確かめる
final class CityCommandsTest {

    private fun world(): WorldParts {
        val graph = TrafficGraph.create(emptyList(), emptyList(), emptySet())
        val layout = CityLayout(TerrainGrid(20, 20, setOf(CellPos(10, 2))))
        val zoning = ZoningMap()
        val queue = EventQueue()
        return WorldParts(SimulationClock(), GroupRegistry(), queue, graph, layout, zoning,
            BuildingLifecycle(queue, layout, zoning), ArrivalScheduler(queue), TripRouteTable(),
            CapacityLedger(graph), HouseholdRegistry())
    }

    // 道路・敷地・用途・建物の操作が、成功すれば状態を変え、拒否されれば理由を返すことを確認する
    @Test
    fun operationsSucceedOrRejectWithReason() {
        val parts = world()
        val commands = CityCommands(parts)
        assertTrue(commands.placeRoad(CellPos(0, 5), CellPos(10, 5)).ok)
        val rejected = commands.placeRoad(CellPos(0, 0), CellPos(3, 3))
        assertFalse(rejected.ok)
        assertEquals("道路は直線でなければなりません（斜めは未対応）", rejected.reason)
        assertTrue(commands.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2)).ok)
        assertTrue(commands.zonePlot(PlotId(1L), ZoneUse.RESIDENTIAL).ok)
        // 用途が違う建物は拒否され、建物は作られない
        val wrongUse = commands.startBuilding(BuildingId(1L), PlotId(1L), ZoneUse.COMMERCIAL, 100L, 0)
        assertFalse(wrongUse.ok)
        assertEquals(null, parts.lifecycle.buildingOf(BuildingId(1L)))
        assertTrue(commands.startBuilding(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 100L, 2).ok)
        assertEquals(BuildingState.UNDER_CONSTRUCTION, parts.lifecycle.buildingOf(BuildingId(1L))?.state)
        // 存在しない敷地の用途指定は拒否される
        assertFalse(commands.zonePlot(PlotId(9L), ZoneUse.OFFICE).ok)
    }
}
