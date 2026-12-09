package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.SimulationClock
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.io.StringReader

// TextFrontEnd が文字だけの画面で操作を受け付け、結果を書くことを確認する
final class TextFrontEndTest {

    // 入力の一行が確定の結果として画面に出て、終端で終わることを確かめる
    @Test
    fun handlesOneCommandLineAndStopsAtEnd() {
        val received = mutableListOf<String>()
        val commands = CommandSession { received.add(it); "結果: $it" }
        val bytes = ByteArrayOutputStream()
        val front = TextFrontEnd(
            SimulationClock(),
            commands,
            BufferedReader(StringReader("撤去 1\n")),
            PrintStream(bytes, true, "UTF-8"),
        )
        val code = front.run()
        val screen = bytes.toString("UTF-8")
        assertEquals(0, code)
        assertEquals(listOf("撤去 1"), received)
        assertTrue(screen.contains("結果: 撤去 1"), screen)
        assertTrue(screen.contains(ScreenTextFrame.GUIDE), screen)
    }

    // 入力が空の終端では、画面を一度だけ出して終わることを確かめる
    @Test
    fun emptyInputRendersOnce() {
        val bytes = ByteArrayOutputStream()
        val front = TextFrontEnd(
            SimulationClock(),
            CommandSession { "" },
            BufferedReader(StringReader("")),
            PrintStream(bytes, true, "UTF-8"),
        )
        assertEquals(0, front.run())
        assertEquals(1, bytes.toString("UTF-8").split(ScreenTextFrame.GUIDE).size - 1)
    }
}
