package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 建物を増やす操作（expandBuilding）が、期の上限・学校の除外・建設の検査を守ることを確かめる
final class ExpandBuildingTest {

    // 道路と敷地（住宅 4 つ・学校 1 つ）を置いた世界を作る。時刻は 0 から始まる
    private fun world(): WorldParts {
        val graph = TrafficGraph.create(emptyList(), emptyList(), emptySet())
        val layout = CityLayout(TerrainGrid(30, 30, emptySet()))
        val zoning = ZoningMap()
        val queue = EventQueue()
        return WorldParts(SimulationClock(), GroupRegistry(), queue, graph, layout, zoning,
            BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L), ArrivalScheduler(queue), TripRouteTable(),
            CapacityLedger(graph), HouseholdRegistry())
    }

    // 道路を一本置き、敷地 1〜4 を住宅、敷地 5 を学校として用途を指定する
    private fun prepare(commands: CityCommands) {
        assertTrue(commands.placeRoad(CellPos(0, 5), CellPos(19, 5)).ok)
        val xs = listOf(2, 5, 8, 11, 14)
        xs.forEachIndexed { index, x ->
            assertTrue(commands.placePlot(PlotId((index + 1).toLong()), PlotRect(CellPos(x, 6), 2, 2)).ok)
        }
        (1..4).forEach { assertTrue(commands.zonePlot(PlotId(it.toLong()), ZoneUse.RESIDENTIAL).ok) }
        assertTrue(commands.zonePlot(PlotId(5L), ZoneUse.SCHOOL).ok)
    }

    // 上限 1 の期では、一棟目は成功し、同じ期の二棟目は上限で拒否されることを確認する
    @Test
    fun firstExpansionSucceedsAndSecondInSamePeriodIsRejected() {
        val parts = world()
        val commands = CityCommands(parts, Treasury(10_000L), 300L, null, 1, 100L)
        prepare(commands)
        assertTrue(commands.expandBuilding(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 100L, 2).ok)
        val second = commands.expandBuilding(BuildingId(2L), PlotId(2L), ZoneUse.RESIDENTIAL, 100L, 2)
        assertFalse(second.ok)
        assertEquals("今期の増設は上限に達しています", second.reason)
        // 拒否された建物は作られない
        assertNull(parts.lifecycle.buildingOf(BuildingId(2L)))
    }

    // 期が変わると増設数が 0 に戻り、再び一棟建てられることを確認する
    @Test
    fun limitResetsWhenThePeriodChanges() {
        val parts = world()
        val commands = CityCommands(parts, Treasury(10_000L), 300L, null, 1, 100L)
        prepare(commands)
        assertTrue(commands.expandBuilding(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 100L, 2).ok)
        assertFalse(commands.expandBuilding(BuildingId(2L), PlotId(2L), ZoneUse.RESIDENTIAL, 100L, 2).ok)
        // 期の途中（tick 99）では、まだ期は変わらない
        parts.clock.advanceTo(99L)
        assertFalse(commands.expandBuilding(BuildingId(2L), PlotId(2L), ZoneUse.RESIDENTIAL, 100L, 2).ok)
        // 次の期（tick 100）になると、再び一棟建てられる
        parts.clock.advanceTo(100L)
        assertTrue(commands.expandBuilding(BuildingId(2L), PlotId(2L), ZoneUse.RESIDENTIAL, 100L, 2).ok)
        assertEquals(BuildingState.UNDER_CONSTRUCTION, parts.lifecycle.buildingOf(BuildingId(2L))?.state)
    }

    // 上限を 2 に設定した都市では、同じ期に二棟まで建てられ、三棟目は拒否されることを確認する
    @Test
    fun configuredLimitAllowsMoreThanOnePerPeriod() {
        val parts = world()
        val commands = CityCommands(parts, Treasury(10_000L), 300L, null, 2, 100L)
        prepare(commands)
        assertTrue(commands.expandBuilding(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 100L, 2).ok)
        assertTrue(commands.expandBuilding(BuildingId(2L), PlotId(2L), ZoneUse.RESIDENTIAL, 100L, 2).ok)
        assertFalse(commands.expandBuilding(BuildingId(3L), PlotId(3L), ZoneUse.RESIDENTIAL, 100L, 2).ok)
    }

    // 学校は増設の対象外として拒否され、増設数も増えないことを確認する
    @Test
    fun schoolIsRejectedAndDoesNotUseTheLimit() {
        val parts = world()
        val commands = CityCommands(parts, Treasury(10_000L), 300L, null, 1, 100L)
        prepare(commands)
        val school = commands.expandBuilding(BuildingId(9L), PlotId(5L), ZoneUse.SCHOOL, 100L, 10)
        assertFalse(school.ok)
        assertEquals("学校は増設の対象外です", school.reason)
        assertNull(parts.lifecycle.buildingOf(BuildingId(9L)))
        // 学校の拒否は増設数を使わないので、同じ期に住宅を一棟建てられる
        assertTrue(commands.expandBuilding(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 100L, 2).ok)
    }

    // 資金が足りない増設は startBuilding の検査で拒否され、増設数も使われないことを確認する
    @Test
    fun startBuildingChecksStillApplyAndRejectedAttemptDoesNotUseTheLimit() {
        val parts = world()
        val treasury = Treasury(100L)
        val commands = CityCommands(parts, treasury, 300L, null, 1, 100L)
        prepare(commands)
        val poor = commands.expandBuilding(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 100L, 2)
        assertFalse(poor.ok)
        assertEquals("資金が足りません（残高 100、必要 300）", poor.reason)
        assertNull(parts.lifecycle.buildingOf(BuildingId(1L)))
        assertEquals(100L, treasury.balance())
        // 資金を得た後は、同じ期の一棟目が成功する（拒否で増設数は増えていない）
        treasury.earn(300L)
        assertTrue(commands.expandBuilding(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 100L, 2).ok)
        assertEquals(100L, treasury.balance())
    }

    // 敷地が無い増設は startBuilding の検査で拒否されることを確認する
    @Test
    fun missingPlotIsRejectedByStartBuildingChecks() {
        val parts = world()
        val commands = CityCommands(parts, Treasury(10_000L), 300L, null, 1, 100L)
        prepare(commands)
        val result = commands.expandBuilding(BuildingId(1L), PlotId(9L), ZoneUse.RESIDENTIAL, 100L, 2)
        assertFalse(result.ok)
        assertNull(parts.lifecycle.buildingOf(BuildingId(1L)))
        // 拒否の後も、同じ期の有効な増設は一棟目として成功する
        assertTrue(commands.expandBuilding(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 100L, 2).ok)
    }

    // 上限 0 の都市では、どの用途も増設できないことを確認する
    @Test
    fun zeroLimitRejectsEveryExpansion() {
        val parts = world()
        val commands = CityCommands(parts, Treasury(10_000L), 300L, null, 0, 100L)
        prepare(commands)
        val result = commands.expandBuilding(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 100L, 2)
        assertFalse(result.ok)
        assertEquals("今期の増設は上限に達しています", result.reason)
    }
}
