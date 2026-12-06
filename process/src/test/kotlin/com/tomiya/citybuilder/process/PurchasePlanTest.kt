package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 購買の量を商品ごとに変えても、需要は住民数と一人あたりの量から、供給は在庫と店舗の枠から求まることを確認する
final class PurchasePlanTest {

    // 住民2人（住宅1棟の住民を2人にする）、食料の一人あたり3、店舗の枠10、店舗の在庫4 → 需要6、供給4、不足2
    @Test
    fun shortageUsesPerGoodQuantity() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        layout.placePlot(PlotId(2L), PlotRect(CellPos(6, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        zoning.setZone(PlotId(2L), ZoneUse.COMMERCIAL)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 10L, 2)
        lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.COMMERCIAL, 0L, 10L, 0)
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        lifecycle.assignResident(BuildingId(1L), CitizenId(1L))
        lifecycle.assignResident(BuildingId(1L), CitizenId(2L))
        val ledger = InventoryLedger()
        ledger.deposit(BuildingId(2L), GoodCategory.FOOD, 4L)
        val quantities = PurchaseQuantities(
            GoodCategory.values().associateWith { if (it == GoodCategory.FOOD) 3L else 0L },
        )
        val plan = PurchasePlan(lifecycle, ledger, storeSlotUnits = 10L, quantities = quantities)
        assertEquals(6L, plan.demand(GoodCategory.FOOD))
        assertEquals(4L, plan.supply(GoodCategory.FOOD))
        assertEquals(2L, plan.shortage(GoodCategory.FOOD))
        assertEquals(0L, plan.demand(GoodCategory.FUEL))
    }

    // 既定の量は全商品を持ち、住民の購買に使わない商品は 0 であることを確認する
    @Test
    fun defaultsCoverEveryGoodAndNonPurchasedAreZero() {
        val defaults = PurchaseQuantities.defaults()
        GoodCategory.values().forEach { assertEquals(true, defaults.perResident(it) >= 0L) }
        assertEquals(0L, defaults.perResident(GoodCategory.FUEL))
        assertEquals(true, defaults.perResident(GoodCategory.FOOD) > defaults.perResident(GoodCategory.DAILY_GOODS))
    }

    // 商品の量が欠けている、または負なら拒否することを確認する
    @Test
    fun missingOrNegativeQuantityIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { PurchaseQuantities(mapOf(GoodCategory.FOOD to 1L)) }
        assertThrows(IllegalArgumentException::class.java) {
            PurchaseQuantities(GoodCategory.values().associateWith { -1L })
        }
    }
}
