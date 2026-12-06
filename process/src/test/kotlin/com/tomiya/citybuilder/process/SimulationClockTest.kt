package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// SimulationClock の単調増加と初期値の不変条件を確認する
final class SimulationClockTest {

    // 初期値が指定どおり設定されることを確認する
    @Test
    fun startsAtGivenTick() {
        assertEquals(10L, SimulationClock(10L).tick)
    }

    // 順方向への進行で時刻が更新されることを確認する
    @Test
    fun advancesForward() {
        val clock = SimulationClock()
        clock.advanceTo(5L)
        clock.advanceTo(5L)
        assertEquals(5L, clock.tick)
    }

    // 逆行が拒否され、時刻が変わらないことを確認する
    @Test
    fun rejectsBackwardMovement() {
        val clock = SimulationClock(7L)
        assertThrows(IllegalArgumentException::class.java) { clock.advanceTo(6L) }
        assertEquals(7L, clock.tick)
    }
}
