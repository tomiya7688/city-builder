package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 待機列の先頭が待ちの辺と停止の時刻を作り、循環検出まで通ることを確認する
final class WaitingLedgerTest {

    /*
    {
      "責務": { "graphOf": "区間1〜3だけを持つ交通グラフを作る（テストの準備）" },
      "戻り値": { "graph": "交通グラフ" }
    }
    */
    private fun graphOf(): TrafficGraph {
        val segments = (1L..3L).map { Segment(SegmentId(it), 10_000L, capacity = 5) }
        return TrafficGraph.create(segments, emptyList(), emptySet())
    }

    private val ledger = WaitingLedger(graphOf())
    private val s1 = SegmentId(1L)
    private val s2 = SegmentId(2L)
    private val s3 = SegmentId(3L)

    // 円環の先頭がすべて待つと、停止時刻を基に循環として報告されることを確認する
    @Test
    fun ringOfHeadsIsReportedAfterThreshold() {
        ledger.enqueue(s1, EntityId(10L), s2, 0L)
        ledger.enqueue(s2, EntityId(20L), s3, 0L)
        ledger.enqueue(s3, EntityId(30L), s1, 0L)
        assertEquals(emptyList<Gridlock>(), ledger.findGridlocks(nowMs = 999L, thresholdMs = 1_000L))
        assertEquals(listOf(Gridlock(listOf(s1, s2, s3))), ledger.findGridlocks(nowMs = 1_000L, thresholdMs = 1_000L))
    }

    // 列の後ろの人の待ちは辺にならず、先頭だけが循環を作ることを確認する
    @Test
    fun onlyHeadProvidesEdge() {
        ledger.enqueue(s1, EntityId(10L), s2, 0L)
        ledger.enqueue(s1, EntityId(11L), s3, 0L)
        assertEquals(mapOf(s1 to s2), ledger.waitsFor())
        assertEquals(2, ledger.waitingCount(s1))
    }

    // 先頭を取り出すと次の人が先頭になり、停止の時刻がその取り出し時刻になることを確認する
    @Test
    fun popHeadResetsStallTimeForNewHead() {
        ledger.enqueue(s1, EntityId(10L), s2, 0L)
        ledger.enqueue(s1, EntityId(11L), s3, 100L)
        assertEquals(EntityId(10L), ledger.popHead(s1, atMs = 500L))
        assertEquals(mapOf(s1 to s3), ledger.waitsFor())
        assertEquals(mapOf(s1 to 500L), ledger.stalledSince())
    }

    // 列が空になると待ちの辺と停止の時刻が消えることを確認する
    @Test
    fun emptyQueueRemovesEdgeAndStall() {
        ledger.enqueue(s1, EntityId(10L), s2, 0L)
        ledger.popHead(s1, atMs = 5L)
        assertEquals(emptyMap<SegmentId, SegmentId>(), ledger.waitsFor())
        assertEquals(emptyMap<SegmentId, Long>(), ledger.stalledSince())
    }

    // 同じ個体の二重待機、未知の区間・待ち先、空の列からの取り出しを拒否することを確認する
    @Test
    fun rejectsInvalidOperations() {
        ledger.enqueue(s1, EntityId(10L), s2, 0L)
        assertThrows(IllegalArgumentException::class.java) { ledger.enqueue(s2, EntityId(10L), s3, 0L) }
        assertThrows(IllegalArgumentException::class.java) { ledger.enqueue(SegmentId(99L), EntityId(11L), s2, 0L) }
        assertThrows(IllegalArgumentException::class.java) { ledger.enqueue(s2, EntityId(11L), SegmentId(99L), 0L) }
        assertThrows(IllegalArgumentException::class.java) { ledger.popHead(s3, atMs = 0L) }
    }

    // 保存の行から戻すと、列の順・先頭の停止時刻・待ち先が元と一致することを確認する
    @Test
    fun exportAndRestoreKeepsOrderAndStallTime() {
        ledger.enqueue(s1, EntityId(10L), s2, 0L)
        ledger.enqueue(s1, EntityId(11L), s3, 50L)
        ledger.popHead(s1, atMs = 70L)
        val restored = WaitingLedger(graphOf())
        restored.restoreWaiters(ledger.exportWaiters())
        assertEquals(EntityId(11L), restored.headOf(s1))
        assertEquals(mapOf(s1 to s3), restored.waitsFor())
        assertEquals(mapOf(s1 to 70L), restored.stalledSince())
    }

    // 同じ区間の行で先頭の停止時刻が揃わなければ拒否することを確認する
    @Test
    fun restoreRejectsMisalignedStallTime() {
        val broken = listOf(
            WaitingLedger.WaitingEntry(s1, EntityId(10L), s2, 0L, 0L),
            WaitingLedger.WaitingEntry(s1, EntityId(11L), s3, 0L, 5L),
        )
        assertThrows(IllegalArgumentException::class.java) { WaitingLedger(graphOf()).restoreWaiters(broken) }
    }

    // 時刻が列の末尾より前の追加を拒否し、列を変えないことを確認する
    @Test
    fun enqueueEarlierThanTailIsRejectedWithoutChange() {
        ledger.enqueue(s1, EntityId(10L), s2, 100L)
        assertThrows(IllegalArgumentException::class.java) { ledger.enqueue(s1, EntityId(11L), s3, 50L) }
        assertEquals(1, ledger.waitingCount(s1))
    }

    // 次の先頭の待ち始めより前の取り出しを拒否し、先頭も停止の時刻も変えないことを確認する
    @Test
    fun popHeadWithBadTimeLeavesStateUnchanged() {
        ledger.enqueue(s1, EntityId(10L), s2, 0L)
        ledger.enqueue(s1, EntityId(11L), s3, 5L)
        assertThrows(IllegalArgumentException::class.java) { ledger.popHead(s1, atMs = 3L) }
        assertEquals(EntityId(10L), ledger.headOf(s1))
        assertEquals(mapOf(s1 to 0L), ledger.stalledSince())
        assertEquals(2, ledger.waitingCount(s1))
    }

    // 途中の行が不正なら、どの行も台帳に入らず、正しい入力で改めて戻せることを確認する
    @Test
    fun restoreIsAtomicAndRetryable() {
        val good = WaitingLedger.WaitingEntry(s1, EntityId(10L), s2, 0L, 0L)
        val bad = WaitingLedger.WaitingEntry(SegmentId(999L), EntityId(11L), s2, 0L, 0L)
        val target = WaitingLedger(graphOf())
        assertThrows(IllegalArgumentException::class.java) { target.restoreWaiters(listOf(good, bad)) }
        assertEquals(0, target.waitingCount(s1))
        target.restoreWaiters(listOf(good))
        assertEquals(EntityId(10L), target.headOf(s1))
    }

    // 先頭の停止時刻が先頭の待ち始めより前の行を拒否することを確認する
    @Test
    fun restoreRejectsStallBeforeHeadArrival() {
        val reversed = listOf(WaitingLedger.WaitingEntry(s1, EntityId(10L), s2, 100L, 50L))
        assertThrows(IllegalArgumentException::class.java) { WaitingLedger(graphOf()).restoreWaiters(reversed) }
    }
}
