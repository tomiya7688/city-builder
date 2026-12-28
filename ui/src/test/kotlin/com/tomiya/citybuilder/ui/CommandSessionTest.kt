package com.tomiya.citybuilder.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

// CommandSession が確定した一行だけを処理へ渡し、結果を保持することを確認する
final class CommandSessionTest {

    // 打った文字を確定すると、処理へ渡して結果を保持することを確かめる
    @Test
    fun enterHandsTheLineToTheHandler() {
        val received = mutableListOf<String>()
        val session = CommandSession { received += it; "結果: $it" }
        "撤去 3".forEach { session.typed(it) }
        assertEquals("結果: 撤去 3", session.enter())
        assertEquals("結果: 撤去 3", session.lastMessage())
        assertEquals(listOf("撤去 3"), received)
    }

    // 空の確定は処理を呼ばず、直前の結果を残すことを確かめる
    @Test
    fun emptyEnterIsIgnored() {
        val received = mutableListOf<String>()
        val session = CommandSession { received += it; "x" }
        assertNull(session.enter())
        session.typed(' ')
        assertNull(session.enter())
        assertEquals("", session.lastMessage())
        assertEquals(emptyList<String>(), received)
    }

    // 削除が一行に反映され、確定後は一行が空に戻ることを確かめる
    @Test
    fun backspaceEditsTheLine() {
        val received = mutableListOf<String>()
        val session = CommandSession { received += it; "ok" }
        "撤去 12".forEach { session.typed(it) }
        session.backspace()
        session.enter()
        assertEquals(listOf("撤去 1"), received)
        assertNull(session.enter())
    }

    // 同じキーが文字としても届いても（削除・確定の制御文字）、一行に入らないことを確かめる
    @Test
    fun controlCharactersFromKeyTypedAreNotInTheLine() {
        val received = mutableListOf<String>()
        val session = CommandSession { received += it; "ok" }
        "撤去 1".forEach { session.typed(it) }
        session.typed('\b')
        session.typed('\n')
        session.enter()
        assertEquals(listOf("撤去 1"), received)
    }

    /*
    {
      "責務": { "noticeShowsMessageAndKeepsInput": "案内の文字は結果の行に出て、入力欄の文字は変わらない" }
    }
    */
    @Test
    fun noticeShowsMessageAndKeepsInput() {
        val session = CommandSession { "" }
        session.typed('a')
        session.notice("案内")
        assertEquals("案内", session.lastMessage())
        assertEquals("a", session.currentLine())
    }
}
