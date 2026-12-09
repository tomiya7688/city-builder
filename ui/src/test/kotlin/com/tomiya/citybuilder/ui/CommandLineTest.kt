package com.tomiya.citybuilder.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// CommandLine が一行の入力を組み立て、確定で空に戻すことを確認する
final class CommandLineTest {

    // 文字の追加と削除が末尾に対して行われることを確かめる
    @Test
    fun typesAndErasesAtTheEnd() {
        val line = CommandLine()
        "撤去 1".forEach { line.type(it) }
        assertEquals("撤去 1", line.text())
        line.backspace()
        assertEquals("撤去 ", line.text())
        line.backspace()
        line.backspace()
        line.backspace()
        line.backspace() // 空でも何も起きない
        assertEquals("", line.text())
    }

    // 制御文字は入力に入らないことを確かめる
    @Test
    fun controlCharactersAreIgnored() {
        val line = CommandLine()
        line.type('\n')
        line.type('\t')
        line.type('a')
        assertEquals("a", line.text())
    }

    // 確定は前後の空白を取り除いて返し、入力を空にすることを確かめる
    @Test
    fun submitTrimsAndClears() {
        val line = CommandLine()
        "  撤去 12  ".forEach { line.type(it) }
        assertEquals("撤去 12", line.submit())
        assertEquals("", line.text())
        assertEquals("", line.submit())
    }

    // 補助面の文字（サロゲートペア）は、削除で二つに割れずに一度に消えることを確かめる
    @Test
    fun surrogatePairIsErasedAsOneCharacter() {
        val line = CommandLine()
        "𠮷".forEach { line.type(it) }
        assertEquals("𠮷", line.text())
        line.backspace()
        assertEquals("", line.text())
    }

    // 書式文字（ゼロ幅空白）と行区切りは入力に入らないことを確かめる
    @Test
    fun formatAndSeparatorCharactersAreIgnored() {
        val line = CommandLine()
        line.type('\u200B')
        line.type('\u2028')
        line.type('b')
        assertEquals("b", line.text())
    }

    // ゼロ幅接合子は絵文字の連続を保つため入力に残ることを確かめる
    @Test
    fun zeroWidthJoinerIsKept() {
        val line = CommandLine()
        line.type('a')
        line.type('\u200D')
        line.type('b')
        assertEquals("a\u200Db", line.text())
    }
}
