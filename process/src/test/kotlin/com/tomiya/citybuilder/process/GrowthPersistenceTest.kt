package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.GrowthRecord
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// 建物の成長が保存と復元で一致し、保存の行が建物IDの昇順になることを確認する
final class GrowthPersistenceTest {

    // 同じ条件で二回上がった建物と、三回目の回数を持つ建物を保存して戻すと、同じ状態になることを確認する
    @Test
    fun roundTripKeepsLevelAndStreak() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(2L), PlotRect(CellPos(6, 6), 2, 2))
        layout.placePlot(PlotId(3L), PlotRect(CellPos(6, 3), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(2L), ZoneUse.COMMERCIAL)
        zoning.setZone(PlotId(3L), ZoneUse.COMMERCIAL)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(3L), PlotId(3L), ZoneUse.COMMERCIAL, 0L, 10L, 0)
        lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.COMMERCIAL, 0L, 10L, 0)
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        val growth = BuildingGrowth(lifecycle, Treasury(1_000L), thresholdBar = 0, requiredPeriods = 2, maxLevel = 3, upgradeCostBase = 0L)
        growth.evaluate(mapOf(ZoneUse.COMMERCIAL to 50))
        growth.evaluate(mapOf(ZoneUse.COMMERCIAL to 50))
        growth.evaluate(mapOf(ZoneUse.COMMERCIAL to 50))
        val parts = WorldParts.empty(SimulationClock(), GroupRegistry(), EventQueue(), TerrainGrid(20, 20, emptySet()))
        val snapshot = WorldSnapshotter().capture(parts, growth = growth)
        assertEquals(listOf(2L, 3L), snapshot.growth.map { it.building })
        assertEquals(GrowthRecord(2L, 2, 1), snapshot.growth.first())
        assertEquals(GrowthRecord(3L, 2, 1), snapshot.growth.last())
        val restored = WorldSnapshotter().restoreGrowth(
            snapshot,
            BuildingGrowth(lifecycle, Treasury(1_000L), thresholdBar = 0, requiredPeriods = 2, maxLevel = 3, upgradeCostBase = 0L),
        )
        assertEquals(growth.exportState(), restored.exportState())
        assertEquals(2, restored.levelOf(BuildingId(2L)))
        assertEquals(2, restored.levelOf(BuildingId(3L)))
    }
}
