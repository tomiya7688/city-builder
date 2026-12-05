package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 下流待ちの循環が、停止の閾値を超えたものだけ重複なく報告されることを確認する
final class GridlockDetectorTest {

    /*
    {
      "責務": { "ids": "番号の列を区間IDの列にする（テストの準備）" },
      "引数": { "raw": "区間の番号" },
      "戻り値": { "ids": "区間IDの列" }
    }
    */
    private fun ids(vararg raw: Long): List<SegmentId> = raw.map { SegmentId(it) }

    /*
    {
      "責務": { "detector": "区間1〜6を既知とする判定器を作る（テストの準備）" },
      "戻り値": { "detector": "判定器" }
    }
    */
    private fun detector() = GridlockDetector(setOf(1L, 2L, 3L, 4L, 5L, 6L).map { SegmentId(it) }.toSet())

    // 三区間の円環がすべて閾値以上止まっていれば、最小のIDから始めて一つの循環として報告することを確認する
    @Test
    fun reportsStalledRingFromSmallestId() {
        val waits = mapOf(SegmentId(2L) to SegmentId(3L), SegmentId(3L) to SegmentId(1L), SegmentId(1L) to SegmentId(2L))
        val stalled = mapOf(SegmentId(1L) to 0L, SegmentId(2L) to 0L, SegmentId(3L) to 0L)
        assertEquals(listOf(Gridlock(ids(1L, 2L, 3L))), detector().detect(waits, stalled, nowMs = 100L, thresholdMs = 50L))
    }

    // 閾値未満の停止は報告しないことを確認する
    @Test
    fun ignoresRingThatMovedRecently() {
        val waits = mapOf(SegmentId(1L) to SegmentId(2L), SegmentId(2L) to SegmentId(1L))
        val stalled = mapOf(SegmentId(1L) to 90L, SegmentId(2L) to 0L)
        assertEquals(emptyList<Gridlock>(), detector().detect(waits, stalled, nowMs = 100L, thresholdMs = 50L))
    }

    // 循環に入らない区間の待ちは報告しないことを確認する
    @Test
    fun ignoresWaitsOutsideAnyRing() {
        val waits = mapOf(SegmentId(4L) to SegmentId(5L))
        val stalled = mapOf(SegmentId(4L) to 0L)
        assertEquals(emptyList<Gridlock>(), detector().detect(waits, stalled, nowMs = 100L, thresholdMs = 10L))
    }

    // 自己循環（一区間が自分の空きを待つ）も、止まっていれば報告することを確認する
    @Test
    fun reportsSelfLoop() {
        val waits = mapOf(SegmentId(5L) to SegmentId(5L))
        val stalled = mapOf(SegmentId(5L) to 0L)
        assertEquals(listOf(Gridlock(ids(5L))), detector().detect(waits, stalled, nowMs = 100L, thresholdMs = 10L))
    }

    // 尾の付いた循環は、尾を含めず循環だけを一度報告することを確認する
    @Test
    fun tailIsNotReportedAndRingIsReportedOnce() {
        // 4 → 1 → 2 → 1（循環は 1 と 2）
        val waits = mapOf(SegmentId(4L) to SegmentId(1L), SegmentId(1L) to SegmentId(2L), SegmentId(2L) to SegmentId(1L))
        val stalled = mapOf(SegmentId(1L) to 0L, SegmentId(2L) to 0L, SegmentId(4L) to 0L)
        assertEquals(listOf(Gridlock(ids(1L, 2L))), detector().detect(waits, stalled, nowMs = 100L, thresholdMs = 10L))
    }

    // 停止の時刻の無い区間を含む循環は、止まっているとみなさず報告しないことを確認する
    @Test
    fun ringWithoutStallTimeIsNotReported() {
        val waits = mapOf(SegmentId(1L) to SegmentId(2L), SegmentId(2L) to SegmentId(1L))
        val stalled = mapOf(SegmentId(1L) to 0L)
        assertEquals(emptyList<Gridlock>(), detector().detect(waits, stalled, nowMs = 100L, thresholdMs = 10L))
    }

    // 経過時間がちょうど閾値のときは報告することを確認する（閾値以上）
    @Test
    fun thresholdIsInclusive() {
        val waits = mapOf(SegmentId(1L) to SegmentId(2L), SegmentId(2L) to SegmentId(1L))
        val stalled = mapOf(SegmentId(1L) to 40L, SegmentId(2L) to 40L)
        assertEquals(listOf(Gridlock(ids(1L, 2L))), detector().detect(waits, stalled, nowMs = 100L, thresholdMs = 60L))
    }

    // 複数の循環は、先頭のIDの昇順に並ぶことを確認する（見つかった順ではない）
    @Test
    fun multipleRingsAreOrderedBySmallestId() {
        // 3 → 4 → 5 → 3 と 2 → 6 → 2
        val waits = mapOf(
            SegmentId(3L) to SegmentId(4L), SegmentId(4L) to SegmentId(5L), SegmentId(5L) to SegmentId(3L),
            SegmentId(2L) to SegmentId(6L), SegmentId(6L) to SegmentId(2L),
        )
        val stalled = listOf(2L, 3L, 4L, 5L, 6L).associate { SegmentId(it) to 0L }
        assertEquals(
            listOf(Gridlock(ids(2L, 6L)), Gridlock(ids(3L, 4L, 5L))),
            detector().detect(waits, stalled, nowMs = 100L, thresholdMs = 10L),
        )
    }

    // 待つ先の区間が既知でない場合も拒否することを確認する
    @Test
    fun rejectsUnknownTargetSegment() {
        assertThrows(IllegalArgumentException::class.java) {
            detector().detect(mapOf(SegmentId(1L) to SegmentId(9L)), emptyMap(), nowMs = 0L, thresholdMs = 0L)
        }
    }

    // 極端に古い停止の時刻でも、止まっている区間を止まっていないと誤らないことを確認する
    @Test
    fun extremeOldStallTimeStillCountsAsStalled() {
        val waits = mapOf(SegmentId(1L) to SegmentId(2L), SegmentId(2L) to SegmentId(1L))
        val stalled = mapOf(SegmentId(1L) to Long.MIN_VALUE, SegmentId(2L) to Long.MIN_VALUE)
        assertEquals(listOf(Gridlock(ids(1L, 2L))), detector().detect(waits, stalled, nowMs = 100L, thresholdMs = 10L))
    }

    // 既知でない区間、負の閾値、現在時刻より後の停止の時刻は拒否することを確認する
    @Test
    fun rejectsBadInput() {
        assertThrows(IllegalArgumentException::class.java) {
            detector().detect(mapOf(SegmentId(9L) to SegmentId(1L)), emptyMap(), nowMs = 0L, thresholdMs = 0L)
        }
        assertThrows(IllegalArgumentException::class.java) { detector().detect(emptyMap(), emptyMap(), nowMs = 0L, thresholdMs = -1L) }
        assertThrows(IllegalArgumentException::class.java) {
            detector().detect(emptyMap(), mapOf(SegmentId(1L) to 200L), nowMs = 100L, thresholdMs = 0L)
        }
    }
}
