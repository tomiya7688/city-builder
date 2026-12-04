package com.tomiya.citybuilder.data

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// SaveHeader の入力検査を確認する
final class SaveHeaderTest {

    // 正しい値で生成でき、値が保持されることを確認する
    @Test
    fun keepsValidValues() {
        val header = SaveHeader(formatVersion = 1, worldId = "world-01")
        assertEquals(1, header.formatVersion)
        assertEquals("world-01", header.worldId)
    }

    // 形式バージョン0が拒否されることを確認する
    @Test
    fun rejectsVersionBelowOne() {
        assertThrows(IllegalArgumentException::class.java) { SaveHeader(0, "world-01") }
    }

    // 空白だけのワールドIDが拒否されることを確認する
    @Test
    fun rejectsBlankWorldId() {
        assertThrows(IllegalArgumentException::class.java) { SaveHeader(1, "   ") }
    }

    // 改行を含むワールドIDを拒否することを確認する（保存の一行目が壊れるため）
    @Test
    fun rejectsLineBreakInWorldId() {
        assertThrows(IllegalArgumentException::class.java) { SaveHeader(1, "a\nTICK 1") }
    }
}
