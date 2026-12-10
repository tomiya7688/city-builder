package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// 維持費が稼働中の建物の棟数と期間の数で決まり、残高を下回らないことを確認する
final class FiscalUpkeepTest {
    // 稼働中の住宅 1 棟・期間 2 回で、維持費 5 × 1 棟 × 2 回 = 10 が残高から引かれることを確認する
    @Test
    fun upkeepIsChargedPerOperatingBuildingAndPeriod() {
        val lifecycle = operatingResidentialLifecycle()
        val treasury = Treasury(100L)
        FiscalPeriod(lifecycle, treasury, taxPerResident = 0L, businessTaxPerBuilding = 0L, upkeepPerBuilding = 5L).apply(2L)
        assertEquals(90L, treasury.balance())
    }

    // 残高が維持費より少ない時は、残高まで引き、借金にならないことを確認する
    @Test
    fun upkeepIsCappedAtTheBalance() {
        val lifecycle = operatingResidentialLifecycle()
        val treasury = Treasury(3L)
        FiscalPeriod(lifecycle, treasury, taxPerResident = 0L, businessTaxPerBuilding = 0L, upkeepPerBuilding = 5L).apply(2L)
        assertEquals(0L, treasury.balance())
    }

    // 稼働中の住宅を 1 棟置いた都市を作る（建設を終え、操業させる）
    private fun operatingResidentialLifecycle(): BuildingLifecycle {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 10L, 2)
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        return lifecycle
    }
}
