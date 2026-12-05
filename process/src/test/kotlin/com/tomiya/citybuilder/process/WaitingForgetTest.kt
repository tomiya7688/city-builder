package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 世界から消えた待機中の個体を、列のどこからでも外せることを確認する
final class WaitingForgetTest {

    private val s1 = SegmentId(1L)
    private val s2 = SegmentId(2L)
    private val graph = TrafficGraph.create(
        listOf(Segment(s1, 10_000L, capacity = 5), Segment(s2, 10_000L, capacity = 5)), emptyList(), emptySet(),
    )

    // 列の後ろの個体を外しても先頭と停止の時刻は変わらないことを確認する
    @Test
    fun forgetMiddleKeepsHeadAndStall() {
        val queue = WaitingLedger(graph)
        queue.enqueue(s1, EntityId(1L), s2, 0L)
        queue.enqueue(s1, EntityId(2L), s2, 5L)
        queue.enqueue(s1, EntityId(3L), s2, 6L)
        assertTrue(queue.forget(EntityId(2L), 10L))
        assertEquals(EntityId(1L), queue.headOf(s1))
        assertEquals(mapOf(s1 to 0L), queue.stalledSince())
        assertEquals(2, queue.waitingCount(s1))
    }

    // 先頭を外すと、次の先頭の停止の時刻が外した時刻になることを確認する
    @Test
    fun forgetHeadResetsStall() {
        val queue = WaitingLedger(graph)
        queue.enqueue(s1, EntityId(1L), s2, 0L)
        queue.enqueue(s1, EntityId(2L), s2, 5L)
        assertTrue(queue.forget(EntityId(1L), 10L))
        assertEquals(EntityId(2L), queue.headOf(s1))
        assertEquals(mapOf(s1 to 10L), queue.stalledSince())
    }

    // 待機中でない個体を外すのは何もしないことを確認する
    @Test
    fun forgetUnknownIsNoOp() {
        val queue = WaitingLedger(graph)
        assertFalse(queue.forget(EntityId(99L), 10L))
    }

    // 次の先頭の待ち始めより前の時刻で先頭を外すと拒否し、状態を変えないことを確認する
    @Test
    fun forgetHeadWithBadTimeLeavesStateUnchanged() {
        val queue = WaitingLedger(graph)
        queue.enqueue(s1, EntityId(1L), s2, 0L)
        queue.enqueue(s1, EntityId(2L), s2, 50L)
        assertThrows(IllegalArgumentException::class.java) { queue.forget(EntityId(1L), 10L) }
        assertEquals(EntityId(1L), queue.headOf(s1))
        assertEquals(2, queue.waitingCount(s1))
    }
}
