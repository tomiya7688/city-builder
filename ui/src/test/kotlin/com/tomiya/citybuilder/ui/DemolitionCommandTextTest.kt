package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.BuildingId
import com.tomiya.citybuilder.process.CommandResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// DemolitionCommandText が入力を撤去の操作へ正しく渡し、結果を文字にすることを確認する
final class DemolitionCommandTextTest {

    // 撤去の操作を記録し、指定した結果を返す（テスト用の撤去の操作）
    private final class Recorder(private val result: CommandResult) {
        val calls = mutableListOf<BuildingId>()
        fun demolish(id: BuildingId): CommandResult {
            calls += id
            return result
        }
    }

    // 成功した撤去は、建物番号を渡して成功の文字を返すことを確かめる
    @Test
    fun successfulDemolitionReportsTheBuilding() {
        val recorder = Recorder(CommandResult.success())
        val text = DemolitionCommandText(recorder::demolish)
        assertEquals("撤去を始めました（建物 12）", text.run("  撤去   12 "))
        assertEquals(listOf(BuildingId(12L)), recorder.calls)
    }

    // 拒否された撤去は、理由を文字にして返すことを確かめる
    @Test
    fun rejectedDemolitionReportsTheReason() {
        val recorder = Recorder(CommandResult.rejected("在学が残る枠を超えるため"))
        val text = DemolitionCommandText(recorder::demolish)
        assertEquals("撤去できません: 在学が残る枠を超えるため", text.run("撤去 3"))
        assertEquals(listOf(BuildingId(3L)), recorder.calls)
    }

    // 番号の境界（1、先頭0、Long の上限）と、上限を超えた番号を確かめる
    @Test
    fun numberBoundariesAreRespected() {
        val recorder = Recorder(CommandResult.success())
        val text = DemolitionCommandText(recorder::demolish)
        assertEquals("撤去を始めました（建物 1）", text.run("撤去 1"))
        assertEquals("撤去を始めました（建物 7）", text.run("撤去 007"))
        assertEquals("撤去を始めました（建物 9223372036854775807）", text.run("撤去 9223372036854775807"))
        assertEquals("建物番号が大きすぎます: 9223372036854775808", text.run("撤去 9223372036854775808"))
        assertEquals(
            listOf(BuildingId(1L), BuildingId(7L), BuildingId(Long.MAX_VALUE)),
            recorder.calls,
        )
    }

    // 形が違う入力や 0 の番号は、撤去の操作を呼ばずに使い方や理由を返すことを確かめる
    @Test
    fun malformedInputNeverReachesDemolition() {
        val recorder = Recorder(CommandResult.success())
        val text = DemolitionCommandText(recorder::demolish)
        assertEquals("使い方: 撤去 <建物番号>", text.run("壊す 3"))
        assertEquals("使い方: 撤去 <建物番号>", text.run("撤去"))
        assertEquals("使い方: 撤去 <建物番号>", text.run("撤去 -1"))
        assertEquals("使い方: 撤去 <建物番号>", text.run("撤去12"))
        assertEquals("建物番号は 1 以上です: 0", text.run("撤去 0"))
        assertEquals("建物番号が大きすぎます: 99999999999999999999", text.run("撤去 99999999999999999999"))
        assertEquals(emptyList<BuildingId>(), recorder.calls)
    }
}
