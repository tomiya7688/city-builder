package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// 工業の不足が、需要を生む建物の数から有効な生産の供給を引いて求まることを確認する
final class IndustrialDemandTest {

    // 需要を生む住宅1棟（必要量4）と、在庫3の工場1棟（枠10）で、需要4−供給3=不足1になることを確認する
    @Test
    fun shortageIsNeedMinusProductionSupply() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        layout.placePlot(PlotId(2L), PlotRect(CellPos(6, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        zoning.setZone(PlotId(2L), ZoneUse.INDUSTRIAL)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 10L, 1)
        lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.INDUSTRIAL, 0L, 10L, 0)
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        val ledger = InventoryLedger()
        ledger.deposit(BuildingId(2L), GoodCategory.BUILDING_MATERIAL, 3L)
        val model = IndustrialDemand(lifecycle, ledger, productionSlotUnits = 10L, perBuildingNeed = 4L, scale = 10L, attractivenessPercent = 100, affordabilityPercent = 100)
        assertEquals(1L, model.shortage(GoodCategory.BUILDING_MATERIAL))
        assertEquals("工場が不足しています", model.reason(GoodCategory.BUILDING_MATERIAL))
        assertEquals(10, model.bar(GoodCategory.BUILDING_MATERIAL))
    }
}
