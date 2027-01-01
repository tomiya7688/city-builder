package com.tomiya.citybuilder.desktop

import com.tomiya.citybuilder.data.SaveFileStore
import com.tomiya.citybuilder.process.CityBalanceReader
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.process.SimulationSettings
import com.tomiya.citybuilder.ui.GraphicsSettings
import com.tomiya.citybuilder.ui.ViewCommandQueue
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path

// 保存した都市へ、読込の操作で実際に戻ることを確認する
final class CitySessionTest {

    // 保存の後に進めた時刻・建物・資金が、読込で保存の時点に戻り、その後も操作できる
    @Test
    fun loadReplacesTheRunningCity(@TempDir dir: Path) {
        val session = session(dir)
        session.run("道路 0 5 20 5")
        session.run("区画 1 1 6 3 8")
        session.run("用途 1 住宅")
        session.run("建設 1 1 住宅 1000")
        session.run("時刻 70000")
        val tick = session.world.parts.clock.tick
        val funds = session.world.parts.treasury.balance()
        assertTrue(session.run("保存 slot1").startsWith("保存しました"))

        session.run("撤去 1")
        session.run("時刻 200000")
        assertNotEquals(tick, session.world.parts.clock.tick)

        assertEquals("読み込みました（slot1）", session.run("読込 slot1"))
        assertEquals(tick, session.world.parts.clock.tick)
        assertEquals(funds, session.world.parts.treasury.balance())
        assertEquals(1, session.world.parts.lifecycle.exportBuildings().size)
        session.run("時刻 80000")
        assertEquals(80000L, session.world.parts.clock.tick)
    }

    // 保存した期の増設回数は読込でも残り、同じ期にもう一度は増設できない
    @Test
    fun loadKeepsTheExpansionCountOfThePeriod(@TempDir dir: Path) {
        val session = session(dir)
        session.run("道路 0 5 20 5")
        session.run("区画 1 1 6 3 8")
        session.run("区画 2 5 6 7 8")
        session.run("用途 1 住宅")
        session.run("用途 2 住宅")
        session.run("増設 1 1 住宅 1000")
        session.run("保存 slot1")
        session.run("読込 slot1")
        assertEquals("できません: 今期の増設は上限に達しています", session.run("増設 2 2 住宅 1000"))
        assertEquals(1, session.world.parts.lifecycle.exportBuildings().size)
    }

    // 読込の後に同じ操作を続けると、読込をせずに続けた都市と、保存の内容と統計が一致する
    @Test
    fun loadedCityContinuesLikeTheUninterruptedOne(@TempDir dir: Path) {
        val session = session(dir)
        listOf(
            "道路 0 5 20 5",
            "区画 1 1 6 3 8", "区画 2 5 6 7 8", "区画 3 9 6 11 8", "区画 4 13 6 15 8",
            "用途 1 住宅", "用途 2 商業", "用途 3 工業", "用途 4 住宅",
            "建設 1 1 住宅 1000", "建設 2 2 商業 1000", "建設 3 3 工業 1000",
            "時刻 130000",
            "保存 middle",
        ).forEach { assertDone(session, it) }
        val rest = listOf("時刻 250000", "増設 4 4 住宅 1000", "時刻 400000", "撤去 2", "時刻 700000")

        val straightMessages = rest.map { session.run(it) }
        assertDone(session, "保存 straight")
        val straight = session.statistics()

        assertDone(session, "読込 middle")
        assertEquals(straightMessages, rest.map { session.run(it) })
        assertDone(session, "保存 reloaded")

        assertEquals(savedText(dir, "straight"), savedText(dir, "reloaded"))
        assertEquals(straight, session.statistics())
    }

    // 時刻の進め方を細かく分けても（期の境目での保存と読込を挟んでも）、一度に進めた都市と保存内容が一致する
    @Test
    fun periodsAreSettledOnceHoweverTimeIsAdvanced(@TempDir dir: Path) {
        val opening = listOf(
            "道路 0 5 20 5",
            "区画 1 1 6 3 8", "区画 2 5 6 7 8", "区画 3 9 6 11 8",
            "用途 1 住宅", "用途 2 商業", "用途 3 工業",
            "建設 1 1 住宅 1000", "建設 2 2 商業 1000", "建設 3 3 工業 1000",
        )
        val once = session(dir)
        opening.forEach { assertDone(once, it) }
        assertDone(once, "時刻 600000")
        assertDone(once, "保存 once")

        val split = session(dir)
        opening.forEach { assertDone(split, it) }
        (7_000L..600_000L step 7_000L).forEach { assertDone(split, "時刻 $it") }
        listOf("時刻 600000", "保存 boundary", "読込 boundary", "時刻 600000", "保存 split").forEach { assertDone(split, it) }

        assertEquals(savedText(dir, "once"), savedText(dir, "split"))
    }

    // 操作が拒否されていないことを確かめて実行する
    private fun assertDone(session: CitySession, line: String) {
        val message = session.run(line)
        assertFalse(message.startsWith("できません"), "$line -> $message")
    }

    // 保存枠のファイルの中身
    private fun savedText(dir: Path, slot: String): String =
        dir.toFile().walk().single { it.isFile && it.nameWithoutExtension == slot }.readText(Charsets.UTF_8)

    // 無い保存枠の読込は拒否し、今の都市をそのまま残す
    @Test
    fun failedLoadKeepsTheCurrentCity(@TempDir dir: Path) {
        val session = session(dir)
        session.run("道路 0 5 20 5")
        val before = session.world
        assertTrue(session.run("読込 missing").startsWith("できません"))
        assertSame(before, session.world)
    }

    // 設定の見本の値で、空の都市の組を作る
    private fun session(dir: Path): CitySession = CitySession(
        CityBalanceReader.parse(File("../config/city-builder.balance.example").readText(Charsets.UTF_8)),
        SimulationClock(),
        SimulationSettings(),
        GraphicsSettings(),
        ViewCommandQueue(),
        SaveFileStore(dir),
    )
}
