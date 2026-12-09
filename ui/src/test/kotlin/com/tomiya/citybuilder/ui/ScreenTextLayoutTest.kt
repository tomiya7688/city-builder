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

    // 改行を含む文字列が改行ごとに分かれ、空の行が残ることを確かめる
    @Test
    fun wrapAllSplitsOnNewlines() {
        assertEquals(listOf("ab", "", "c"), ScreenTextLayout.wrapAll("ab\n\nc", 10))
    }

    // 上限を超える時も入力行が残り、結果は先頭から残りの行数の分だけ置かれることを確かめる
    @Test
    fun fitKeepsInputAndTruncatesResult() {
        val lines = ScreenTextLayout.fit(
            head = listOf("時刻", "案内"),
            input = listOf("> 撤去 1"),
            result = listOf("r1", "r2", "r3", "r4"),
            maxLines = 5,
        )
        assertEquals(listOf("時刻", "案内", "> 撤去 1", "r1", "r2"), lines)
    }

    // 上限に余裕がある時は頭・入力・結果の全部を順に並べることを確かめる
    @Test
    fun fitKeepsEverythingWhenItFits() {
        assertEquals(
            listOf("時刻", "案内", "> a", "結果"),
            ScreenTextLayout.fit(listOf("時刻", "案内"), listOf("> a"), listOf("結果"), 12),
        )
    }
}
