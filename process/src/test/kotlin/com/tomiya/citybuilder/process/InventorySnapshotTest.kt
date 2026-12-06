package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.StockRecord
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 在庫と輸送中の数が、保存と復元で同じ数に戻ることを確認する
final class InventorySnapshotTest {

    // 在庫と輸送中の数が保存され、復元後も建物ごとの在庫と輸送中の数が一致することを確認する
    @Test
    fun stockAndTransitSurviveSaveAndRestore() {
        val parts = WorldParts.empty(SimulationClock(), GroupRegistry(), EventQueue(), TerrainGrid(20, 20, emptySet()))
        val inventory = InventoryLedger()
        inventory.deposit(BuildingId(1L), GoodCategory.FOOD, 6L)
        inventory.deposit(BuildingId(2L), GoodCategory.DAILY_GOODS, 3L)
        inventory.startShipment(BuildingId(1L), GoodCategory.FOOD, 2L)
        val snapshot = WorldSnapshotter().capture(parts, null, inventory)
        assertEquals(listOf(StockRecord(1L, "FOOD", 4L), StockRecord(2L, "DAILY_GOODS", 3L)), snapshot.stock)
        val restored = WorldSnapshotter().restoreInventory(snapshot)
        assertEquals(4L, restored.stockAt(BuildingId(1L), GoodCategory.FOOD))
        assertEquals(3L, restored.stockAt(BuildingId(2L), GoodCategory.DAILY_GOODS))
        assertEquals(2L, restored.inTransit(GoodCategory.FOOD))
        assertEquals(0L, restored.inTransit(GoodCategory.DAILY_GOODS))
    }

    // 同じ建物と商品の在庫が二度現れる保存は、復元で拒否されることを確認する
    @Test
    fun restoreRejectsDuplicateStockRecord() {
        val parts = WorldParts.empty(SimulationClock(), GroupRegistry(), EventQueue(), TerrainGrid(20, 20, emptySet()))
        val snapshot = WorldSnapshotter().capture(parts, null, InventoryLedger())
        val broken = snapshot.copy(stock = listOf(StockRecord(1L, "FOOD", 1L), StockRecord(1L, "FOOD", 2L)))
        assertThrows(IllegalArgumentException::class.java) { WorldSnapshotter().restoreInventory(broken) }
    }
}
