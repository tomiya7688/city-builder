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
            BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L), ArrivalScheduler(queue), TripRouteTable(),
            CapacityLedger(graph), HouseholdRegistry())
    }

    // 道路・敷地・用途・建物の操作が、成功すれば状態を変え、拒否されれば理由を返すことを確認する
    @Test
    fun operationsSucceedOrRejectWithReason() {
        val parts = world()
        val commands = CityCommands(parts, Treasury(1_000L), 300L)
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
        val treasury = Treasury(1_000L)
        val paying = CityCommands(parts, treasury, 300L)
        assertFalse(paying.startBuilding(BuildingId(1L), PlotId(1L), ZoneUse.COMMERCIAL, 100L, 2).ok)
        assertEquals(1_000L, treasury.balance())
        assertTrue(paying.startBuilding(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 100L, 2).ok)
        assertEquals(700L, treasury.balance())
        assertEquals(BuildingState.UNDER_CONSTRUCTION, parts.lifecycle.buildingOf(BuildingId(1L))?.state)
        // 存在しない敷地の用途指定は拒否される
        assertFalse(commands.zonePlot(PlotId(9L), ZoneUse.OFFICE).ok)
    }

    // 建物が建っている敷地の用途は変えられず、理由が返ることを確認する
    @Test
    fun cannotRezoneAPlotWithABuilding() {
        val parts = world()
        val commands = CityCommands(parts, Treasury(1_000L), 300L)
        commands.placeRoad(CellPos(0, 5), CellPos(10, 5))
        commands.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        commands.zonePlot(PlotId(1L), ZoneUse.RESIDENTIAL)
        commands.startBuilding(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 100L, 2)
        val result = commands.zonePlot(PlotId(1L), ZoneUse.COMMERCIAL)
        assertFalse(result.ok)
        assertEquals("建物がある敷地の用途は変えられません", result.reason)
        assertEquals(ZoneUse.RESIDENTIAL, parts.zoning.zoneOf(PlotId(1L)))
    }

    // 資金が足りない建設は拒否され、建物も資金も変わらないことを確認する
    @Test
    fun rejectsConstructionWithoutFundsAndChangesNothing() {
        val parts = world()
        val treasury = Treasury(100L)
        val commands = CityCommands(parts, treasury, 300L)
        commands.placeRoad(CellPos(0, 5), CellPos(10, 5))
        commands.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        commands.zonePlot(PlotId(1L), ZoneUse.RESIDENTIAL)
        val result = commands.startBuilding(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 100L, 2)
        assertFalse(result.ok)
        assertEquals("資金が足りません（残高 100、必要 300）", result.reason)
        assertEquals(null, parts.lifecycle.buildingOf(BuildingId(1L)))
        assertEquals(100L, treasury.balance())
    }

    // 完成の時刻が扱える範囲を超える建設と、同じ建設の再送は拒否され、建物も資金も二重に変わらないことを確認する
    @Test
    fun rejectsOverflowingDurationAndResentConstructionWithoutCharging() {
        val parts = world()
        val treasury = Treasury(1_000L)
        val commands = CityCommands(parts, treasury, 300L)
        commands.placeRoad(CellPos(0, 5), CellPos(10, 5))
        commands.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        commands.zonePlot(PlotId(1L), ZoneUse.RESIDENTIAL)
        parts.clock.advanceTo(1_000L)
        val overflow = commands.startBuilding(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, Long.MAX_VALUE, 2)
        assertFalse(overflow.ok)
        assertEquals(null, parts.lifecycle.buildingOf(BuildingId(1L)))
        assertEquals(1_000L, treasury.balance())
        assertTrue(parts.queue.exportState().events.isEmpty())
        assertTrue(commands.startBuilding(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 100L, 2).ok)
        assertFalse(commands.startBuilding(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 100L, 2).ok)
        assertEquals(700L, treasury.balance())
    }
}
