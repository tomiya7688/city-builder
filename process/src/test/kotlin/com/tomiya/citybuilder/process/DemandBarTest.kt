package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 需要バーが不足・魅力・手頃さに従い、0〜100に収まることを確認する
final class DemandBarTest {

    // 不足が無いか余っていれば需要は0になることを確認する
    @Test
    fun noShortageMeansNoDemand() {
        val bar = DemandBar()
        assertEquals(0, bar.bar(0L, 10L, 100, 100))
        assertEquals(0, bar.bar(-5L, 10L, 100, 100))
    }

    // 不足が基準の規模と同じなら100、半分なら50になり、魅力と手頃さで掛けて減ることを確認する
    @Test
    fun scalesByShortageAndModifiers() {
        val bar = DemandBar()
        assertEquals(100, bar.bar(10L, 10L, 100, 100))
        assertEquals(50, bar.bar(5L, 10L, 100, 100))
        assertEquals(50, bar.bar(10L, 10L, 50, 100))
        assertEquals(25, bar.bar(10L, 10L, 50, 50))
    }

    // 不足が大きくても需要は100を超えず、魅力が大きくても100に収まることを確認する
    @Test
    fun clampsToZeroToHundred() {
        val bar = DemandBar()
        assertEquals(100, bar.bar(1_000L, 10L, 100, 100))
        assertEquals(100, bar.bar(10L, 10L, 300, 300))
    }

    // 基準の規模や係数が不正なら拒否されることを確認する
    @Test
    fun rejectsInvalidParameters() {
        val bar = DemandBar()
        assertThrows(IllegalArgumentException::class.java) { bar.bar(1L, 0L, 100, 100) }
        assertThrows(IllegalArgumentException::class.java) { bar.bar(1L, 1L, -1, 100) }
    }
}
