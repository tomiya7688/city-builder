package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// 商業の不足が、購買需要から既存の有効な供給を引いて求まることを確認する
final class CommercialDemandTest {

    // 住民0人（需要0）で、在庫4の店舗1軒があると供給4になり、不足は−4になることを確認する
    @Test
    fun shortageIsPurchaseDemandMinusEffectiveSupply() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.COMMERCIAL)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.COMMERCIAL, 0L, 10L, 0)
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        val ledger = InventoryLedger()
        ledger.deposit(BuildingId(1L), GoodCategory.FOOD, 4L)
        val demand = CommercialDemand(lifecycle, ledger, storeSlotUnits = 10L, perResidentPurchase = 3L)
        assertEquals(-4L, demand.shortage(GoodCategory.FOOD))
        assertEquals(0L, demand.shortage(GoodCategory.DAILY_GOODS))
    }

    // 店舗の枠が在庫より小さい時は、枠の分だけが供給になることを確認する
    @Test
    fun supplyIsCappedByStoreSlot() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.COMMERCIAL)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.COMMERCIAL, 0L, 10L, 0)
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        val ledger = InventoryLedger()
        ledger.deposit(BuildingId(1L), GoodCategory.FOOD, 9L)
        val demand = CommercialDemand(lifecycle, ledger, storeSlotUnits = 2L, perResidentPurchase = 0L)
        // 需要0、枠2で供給は2、不足は−2になる
        assertEquals(-2L, demand.shortage(GoodCategory.FOOD))
    }
}
