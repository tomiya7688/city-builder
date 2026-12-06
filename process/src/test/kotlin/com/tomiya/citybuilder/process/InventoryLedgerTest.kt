package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 在庫の台帳が、入れる・輸送する・出す操作で数を二重に数えないことを確認する
final class InventoryLedgerTest {

    // 入れた在庫が建物ごとに残り、合計に含まれることを確認する
    @Test
    fun depositKeepsStockPerBuilding() {
        val ledger = InventoryLedger()
        ledger.deposit(BuildingId(1L), GoodCategory.FOOD, 5L)
        ledger.deposit(BuildingId(2L), GoodCategory.FOOD, 3L)
        assertEquals(5L, ledger.stockAt(BuildingId(1L), GoodCategory.FOOD))
        assertEquals(8L, ledger.totalStock(GoodCategory.FOOD))
        assertEquals(0L, ledger.totalStock(GoodCategory.DAILY_GOODS))
    }

    // 輸送の間は、出発元の在庫と輸送中の合計が変わらないことを確認する
    @Test
    fun shipmentMovesStockWithoutDoubleCounting() {
        val ledger = InventoryLedger()
        ledger.deposit(BuildingId(1L), GoodCategory.FOOD, 10L)
        ledger.startShipment(BuildingId(1L), GoodCategory.FOOD, 4L)
        assertEquals(6L, ledger.stockAt(BuildingId(1L), GoodCategory.FOOD))
        assertEquals(4L, ledger.inTransit(GoodCategory.FOOD))
        assertEquals(6L, ledger.totalStock(GoodCategory.FOOD))
        ledger.arriveShipment(BuildingId(2L), GoodCategory.FOOD, 4L)
        assertEquals(0L, ledger.inTransit(GoodCategory.FOOD))
        assertEquals(4L, ledger.stockAt(BuildingId(2L), GoodCategory.FOOD))
        assertEquals(10L, ledger.totalStock(GoodCategory.FOOD))
    }

    // 在庫が足りない輸送と、数量が1未満の操作を拒否し、台帳を変えないことを確認する
    @Test
    fun rejectsShortStockAndEmptyAmounts() {
        val ledger = InventoryLedger()
        ledger.deposit(BuildingId(1L), GoodCategory.FOOD, 2L)
        assertThrows(IllegalArgumentException::class.java) { ledger.startShipment(BuildingId(1L), GoodCategory.FOOD, 3L) }
        assertThrows(IllegalArgumentException::class.java) { ledger.deposit(BuildingId(1L), GoodCategory.FOOD, 0L) }
        assertEquals(2L, ledger.stockAt(BuildingId(1L), GoodCategory.FOOD))
        assertEquals(0L, ledger.inTransit(GoodCategory.FOOD))
    }
}
