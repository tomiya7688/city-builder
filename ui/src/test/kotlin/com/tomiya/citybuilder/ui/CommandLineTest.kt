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
}
