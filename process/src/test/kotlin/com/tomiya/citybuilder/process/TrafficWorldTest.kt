package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 世界の時間の進行で、個体の所属・容量・待機列が一貫して更新されることを確認する
final class TrafficWorldTest {

    private val a = Segment(SegmentId(1L), 10_000L, capacity = 5)
    private val b = Segment(SegmentId(2L), 10_000L, capacity = 1)
    private val ab = Boundary(BoundaryId(10L), a.id, b.id, conflictZone = null)
    private val graph = TrafficGraph.create(listOf(a, b), listOf(ab), emptySet())

    /*
    {
      "責務": { "requestFor": "境界の移動要求を作る（テストの準備）" },
      "引数": { "ids": "対象の個体ID" },
      "戻り値": { "request": "移動要求" }
    }
    */
    private fun requestFor(vararg ids: Long) = MoveRequest(1L, ids.map { EntityId(it) }.toSet(), ab, 0L, 0L)

    // 容量が1のとき、一人が通り、もう一人は列に入り、一人目が消えると二人目が次の一歩で通ることを確認する
    @Test
    fun vanishedHeadLetsNextPersonPass() {
        val world = TrafficWorld(graph)
        world.place(EntityId(1L), EntityPlacement(a.id, MoveState.WAITING_AT_BOUNDARY, 0L))
        world.place(EntityId(2L), EntityPlacement(a.id, MoveState.WAITING_AT_BOUNDARY, 0L))
        world.tick(listOf(requestFor(1L, 2L)), emptySet(), { true }, 100L, 1_000L)
        assertEquals(b.id, world.placementOf(EntityId(1L))!!.segment)
        assertEquals(a.id, world.placementOf(EntityId(2L))!!.segment)
        world.tick(emptyList(), setOf(EntityId(1L)), { true }, 200L, 1_000L)
        assertNull(world.placementOf(EntityId(1L)))
        val result = world.tick(listOf(requestFor(2L)), emptySet(), { true }, 300L, 1_000L)
        assertEquals(b.id, world.placementOf(EntityId(2L))!!.segment)
        assertEquals(1, result.updates.size)
    }

    // 登録済みの個体を二度登録すると拒否することを確認する
    @Test
    fun duplicatePlaceIsRejected() {
        val world = TrafficWorld(graph)
        world.place(EntityId(1L), EntityPlacement(a.id, MoveState.ON_SEGMENT, 0L))
        assertThrows(IllegalArgumentException::class.java) { world.place(EntityId(1L), EntityPlacement(a.id, MoveState.ON_SEGMENT, 0L)) }
    }
}
