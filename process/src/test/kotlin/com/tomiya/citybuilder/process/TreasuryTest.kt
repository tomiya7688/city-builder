package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 資金の収入・支出と、残高を超える支出の拒否を確認する
final class TreasuryTest {

    // 収入で増え、支出で減り、残高を超える支出は何も変えずに拒否されることを確認する
    @Test
    fun spendingNeverGoesNegative() {
        val treasury = Treasury(100L)
        treasury.earn(50L)
        treasury.spend(120L)
        assertEquals(30L, treasury.balance())
        assertThrows(IllegalArgumentException::class.java) { treasury.spend(31L) }
        assertEquals(30L, treasury.balance())
    }

    // 初期残高や金額が負の操作を拒否することを確認する
    @Test
    fun rejectsNegativeAmounts() {
        assertThrows(IllegalArgumentException::class.java) { Treasury(-1L) }
        assertThrows(IllegalArgumentException::class.java) { Treasury(0L).earn(-1L) }
        assertThrows(IllegalArgumentException::class.java) { Treasury(0L).spend(-1L) }
    }
}
