package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.ActivityKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 一日の推移が 24 行の文字になり、最大人数の時刻の棒が最大幅になることを確認する
final class ActivityProfileTextTest {

    // 24 時間分の推移を作る（既定は全員家、10 時だけ勤務 4 人）
    private fun profile(): List<Map<ActivityKind, Int>> = (0..23).map { hour ->
        mapOf(
            ActivityKind.SCHOOL to 0,
            ActivityKind.WORK to if (hour == 10) 4 else 0,
            ActivityKind.SHOP to 0,
            ActivityKind.HOME to if (hour == 10) 0 else 4,
        )
    }

    // 行数が 24 で、各行が時刻から始まることを確認する
    @Test
    fun rendersTwentyFourHourLines() {
        val lines = ActivityProfileText(barWidth = 8).render(profile())
        assertEquals(24, lines.size)
        assertEquals("00時", lines[0].substring(0, 3))
        assertEquals("23時", lines[23].substring(0, 3))
    }

    // 最大人数の行の勤務の棒は最大幅になり、人数 0 の種類は空の棒になることを確認する
    @Test
    fun barsScaleToMaximum() {
        val lines = ActivityProfileText(barWidth = 8).render(profile())
        val peak = lines[10]
        assertEquals(true, peak.contains("勤務 ########"))
        assertEquals(true, lines[0].contains("学校   勤務   買物   家 ########"))
    }

    // 不正な幅と推移の長さは拒否されることを確認する
    @Test
    fun invalidInputsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { ActivityProfileText(0) }
        assertThrows(IllegalArgumentException::class.java) { ActivityProfileText(4).render(emptyList()) }
    }
}
