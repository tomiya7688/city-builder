package com.tomiya.citybuilder.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// ScreenTextLayout が文字の区切りと行数の上限を正しく扱うことを確認する
final class ScreenTextLayoutTest {

    // 桁数の範囲内の文字列は一行のまま返ることを確かめる
    @Test
    fun keepsShortTextAsOneLine() {
        assertEquals(listOf("操作は未接続です"), ScreenTextLayout.wrap("操作は未接続です", 40))
    }

    // 桁数を超えた文字列は指定の桁数ごとに区切られることを確かめる
    @Test
    fun splitsLongTextByColumns() {
        assertEquals(listOf("あいう", "えお"), ScreenTextLayout.wrap("あいうえお", 3))
    }

    // サロゲートペアの文字が途中で割れないことを確かめる
    @Test
    fun keepsSurrogatePairsWhole() {
        // 𠮷 は一つのコードポイントで二つの char を使う
        assertEquals(listOf("𠮷あ", "い"), ScreenTextLayout.wrap("𠮷あい", 2))
    }

    // 空の文字列は行を作らないことを確かめる
    @Test
    fun emptyTextHasNoLines() {
        assertEquals(emptyList<String>(), ScreenTextLayout.wrap("", 10))
    }

    // 桁数が一未満の時は拒否されることを確かめる
    @Test
    fun rejectsZeroColumns() {
        assertThrows(IllegalArgumentException::class.java) { ScreenTextLayout.wrap("あ", 0) }
    }

    // 行数が上限以下ならそのまま返ることを確かめる
    @Test
    fun keepsLinesWithinTheLimit() {
        assertEquals(listOf("a", "b"), ScreenTextLayout.limitLines(listOf("a", "b"), 2))
    }

    // 行数が上限を超えた時は新しい行（末尾）を残すことを確かめる
    @Test
    fun keepsNewestLinesWhenOverTheLimit() {
        assertEquals(listOf("c", "d"), ScreenTextLayout.limitLines(listOf("a", "b", "c", "d"), 2))
    }

    // 行数の上限が一未満の時は拒否されることを確かめる
    @Test
    fun rejectsZeroLines() {
        assertThrows(IllegalArgumentException::class.java) { ScreenTextLayout.limitLines(listOf("a"), 0) }
    }
}
