package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// 税収と維持費が住民と稼働中の建物から求まり、払えない分は未払いになることを確認する
final class FiscalPeriodTest {

    // 税収が入り、維持費が払え、足りない分は未払いとして返ることを確認する
    @Test
    fun taxAddsAndUpkeepIsPaidOrReportedUnpaid() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 10L, 2)
        queue.popNext()?.let { lifecycle.handleEvent(it) }
        lifecycle.assignResident(BuildingId(1L), CitizenId(7L))
        lifecycle.assignResident(BuildingId(1L), CitizenId(8L))
        val treasury = Treasury(10L)
        // 税収 2人×20 = 40、維持費 1棟×50 = 50。残高 10+40 = 50 で全額払える
        assertEquals(0L, FiscalPeriod(lifecycle, treasury, 20L, 50L).apply())
        assertEquals(0L, treasury.balance())
        // 次の期間: 税収 40、残高 40、維持費 50 → 40 だけ払え、10 が未払い
        assertEquals(10L, FiscalPeriod(lifecycle, treasury, 20L, 50L).apply())
        assertEquals(0L, treasury.balance())
    }
}
