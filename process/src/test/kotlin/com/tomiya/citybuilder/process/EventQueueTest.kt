package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// EventQueue の安定順序・取消し・失効蓄積の抑制・逆行拒否を確認する（RUNTIME_PROTOCOL §3、CB-SDD 4.3）
final class EventQueueTest {

    // 時刻、ラウンド、位相、登録順の順に取り出されることを確認する
    @Test
    fun popsInStableOrderOfTimeRoundPhaseSequence() {
        val queue = EventQueue()
        queue.schedule(5L, 0, EventPhase.MOVE_COMPLETE, "late")
        queue.schedule(2L, 0, EventPhase.BOUNDARY, "t2-boundary")
        queue.schedule(2L, 0, EventPhase.INPUT, "t2-input")
        queue.schedule(2L, 0, EventPhase.INPUT, "t2-input-second")
        val order = generateSequence { queue.popNext() }.map { it.payload }.toList()
        assertEquals(listOf("t2-input", "t2-input-second", "t2-boundary", "late"), order)
    }

    // 同時刻で位相を逆行する登録は拒否し、次のラウンドなら受け付けることを確認する（t=7 の青と進入の例）
    @Test
    fun rejectsPhaseRegressionAtSameInstantButAllowsNextRound() {
        val queue = EventQueue()
        queue.schedule(7L, 0, EventPhase.BOUNDARY, "entry")
        assertEquals("entry", queue.popNext()?.payload)
        // 同じラウンドで、既に取り出した位相より前の信号変更は登録できない
        assertThrows(IllegalArgumentException::class.java) {
            queue.schedule(7L, 0, EventPhase.CONDITION, "green")
        }
        // ラウンドを1つ進めれば、同じ時刻でも登録して順番どおり処理できる
        queue.schedule(7L, 1, EventPhase.CONDITION, "green")
        assertEquals("green", queue.popNext()?.payload)
    }

    // 過去の時刻への登録を拒否することを確認する
    @Test
    fun rejectsSchedulingBeforeLastPoppedTime() {
        val queue = EventQueue()
        queue.schedule(10L, 0, EventPhase.INPUT, "now")
        queue.popNext()
        assertThrows(IllegalArgumentException::class.java) {
            queue.schedule(9L, 0, EventPhase.INPUT, "past")
        }
    }

    // 取消しは取り出しから除外し、二重取消しや取出し後の取消しは false を返すことを確認する
    @Test
    fun cancelRemovesEventAndReportsDoubleCancel() {
        val queue = EventQueue()
        val keep = queue.schedule(3L, 0, EventPhase.MOVE_COMPLETE, "keep")
        val drop = queue.schedule(1L, 0, EventPhase.MOVE_COMPLETE, "drop")
        assertTrue(queue.cancel(drop))
        assertFalse(queue.cancel(drop))
        assertEquals("keep", queue.popNext()?.payload)
        // 取り出し済みのイベントは取消せない
        assertFalse(queue.cancel(keep))
        assertNull(queue.popNext())
    }

    // 同一時刻に上限を超えた取り出しを検出して失敗させることを確認する（ループの疑い）
    @Test
    fun failsWhenEventsAtSameInstantExceedLimit() {
        val queue = EventQueue(maxEventsPerInstant = 3)
        repeat(4) { queue.schedule(1L, 0, EventPhase.PROJECTION, it) }
        repeat(3) { queue.popNext() }
        assertThrows(IllegalStateException::class.java) { queue.popNext() }
    }

    // 取消しが多く溜まったときに再構築され、残りが正しい順序で取り出されることを確認する（RK-02）
    @Test
    fun compactsCanceledEventsAndKeepsOrder() {
        val queue = EventQueue()
        val tokens = (0 until 200).map { i ->
            queue.schedule(i.toLong(), 0, EventPhase.MOVE_COMPLETE, i)
        }
        // 偶数番目以外の150件を取消す
        tokens.filterIndexed { index, _ -> index % 4 != 0 }.take(150).forEach { queue.cancel(it) }
        assertEquals(50, queue.liveCount())
        val remaining = generateSequence { queue.popNext() }.map { it.payload as Int }.toList()
        assertEquals(50, remaining.size)
        assertEquals(remaining.sorted(), remaining)
    }
}
