package com.tomiya.citybuilder.desktop

import com.tomiya.citybuilder.data.SaveFileStore
import com.tomiya.citybuilder.process.CityBalanceReader
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.process.SimulationSettings
import com.tomiya.citybuilder.ui.GraphicsSettings
import com.tomiya.citybuilder.ui.ViewCommandQueue
import org.junit.jupiter.api.Assertions.assertEquals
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
