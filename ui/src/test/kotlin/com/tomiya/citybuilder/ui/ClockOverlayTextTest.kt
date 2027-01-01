package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.SimulationClock
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// ClockOverlayText が論理時刻を読み取って表示するだけであることを確認する
final class ClockOverlayTextTest {

    // 表示文字列が現在の論理時刻を反映することを確認する
    @Test
    fun reflectsCurrentTick() {
        val clock = SimulationClock(3L)
        val text = ClockOverlayText { clock.tick }
        assertEquals("tick=3", text.label())
        clock.advanceTo(8L)
        assertEquals("tick=8", text.label())
    }
}
