package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 設定の文字列と処理の設定の検証を確かめる
final class SimulationSettingsTest {

    // 設定が無い時は既定値になることを確かめる
    @Test
    fun missingKeyUsesDefault() {
        assertEquals(SimulationSettings.DEFAULT_STEP_MILLIS, SimulationSettings.from(emptyMap()).stepMillis)
    }

    // 有効な値は読み取られ、他の接頭辞のキーは無視されることを確かめる
    @Test
    fun readsStepAndIgnoresOtherPrefixes() {
        val pairs = SettingsText.parse("# 処理\nsimulation.step_ms = 250\ngraphics.fps=60\n")
        assertEquals(250L, SimulationSettings.from(pairs).stepMillis)
    }

    // 範囲外・数値でない・未知のキーは拒否されることを確かめる
    @Test
    fun rejectsBadValues() {
        assertThrows(IllegalArgumentException::class.java) { SimulationSettings.from(mapOf("simulation.step_ms" to "0")) }
        assertThrows(IllegalArgumentException::class.java) { SimulationSettings.from(mapOf("simulation.step_ms" to "abc")) }
        assertThrows(IllegalArgumentException::class.java) { SimulationSettings.from(mapOf("simulation.speed" to "1")) }
    }

    // 形の誤りと重複は設定の文字列の段階で拒否されることを確かめる
    @Test
    fun rejectsBadLinesAndDuplicates() {
        assertThrows(IllegalArgumentException::class.java) { SettingsText.parse("no equal sign") }
        assertThrows(IllegalArgumentException::class.java) { SettingsText.parse("a=1\na=2") }
    }

    // 自動の時刻の進みは既定で有効で、true と false だけを受け付けることを確かめる
    @Test
    fun realtimeDefaultsOnAndOnlyAcceptsBooleans() {
        assertEquals(true, SimulationSettings.from(emptyMap()).realtime)
        assertEquals(false, SimulationSettings.from(mapOf("simulation.realtime" to "false")).realtime)
        assertEquals(true, SimulationSettings.from(mapOf("simulation.realtime" to "true")).realtime)
        assertThrows(IllegalArgumentException::class.java) { SimulationSettings.from(mapOf("simulation.realtime" to "yes")) }
    }
}
