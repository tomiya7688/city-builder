package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

/*
{
  "責務": { "ExternalPortTest": "域外貿易の輸出入記録・純輸出計算・来訪者集計・負値拒否を検証する" }
}
*/
final class ExternalPortTest {
    /*
    {
      "責務": { "tracksImportsExportsAndVisitors": "輸出入の純額と来訪者合計を確かめる" }
    }
    */
    @Test
    fun tracksImportsExportsAndVisitors() {
        val ledger = ExternalPortLedger()
        ledger.recordImport(GoodCategory.FOOD, 30L)
        ledger.recordExport(GoodCategory.FOOD, 50L)
        ledger.recordImport(GoodCategory.FUEL, 12L)
        ledger.recordVisitors(120L)

        assertEquals(20L, ledger.netTrade(GoodCategory.FOOD))
        assertEquals(-12L, ledger.netTrade(GoodCategory.FUEL))
        assertEquals(120L, ledger.totalVisitors())
    }

    /*
    {
      "責務": { "rejectsNegativeValues": "負の輸出入・来訪者数を拒否することを確かめる" }
    }
    */
    @Test
    fun rejectsNegativeValues() {
        val ledger = ExternalPortLedger()
        assertThrows(IllegalArgumentException::class.java) { ledger.recordImport(GoodCategory.FOOD, -1L) }
        assertThrows(IllegalArgumentException::class.java) { ledger.recordExport(GoodCategory.FOOD, -1L) }
        assertThrows(IllegalArgumentException::class.java) { ledger.recordVisitors(-1L) }
    }
}
