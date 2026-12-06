package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 境界の待機列が、先頭だけを通し、容量待ちを列へ入れ、通った先頭を外すことを確認する
final class BoundaryQueueTest {

    private val sidewalk = Segment(SegmentId(1L), 10_000L, capacity = 50)
    private val crosswalk = Segment(SegmentId(2L), 12_000L, capacity = 3)
    private val entry = Boundary(BoundaryId(10L), sidewalk.id, crosswalk.id, conflictZone = null)
    private val graph = TrafficGraph.create(listOf(sidewalk, crosswalk), listOf(entry), emptySet())

    /*
    {
      "責務": { "waitingHere": "出発区間で境界の手前に待つ個体の所属を作る（テストの準備）" },
      "戻り値": { "placement": "待機中の所属" }
    }
    */
    private fun waitingHere(): EntityPlacement = EntityPlacement(sidewalk.id, MoveState.WAITING_AT_BOUNDARY, 0L)

    /*
    {
      "責務": { "requestOf": "対象IDを要求にまとめる（テストの準備）" },
      "引数": { "ids": "対象の個体ID" },
      "戻り値": { "request": "移動要求" }
    }
    */
    private fun requestOf(vararg ids: Long): MoveRequest = MoveRequest(
        requestId = 1L,
        entityIds = ids.map { EntityId(it) }.toSet(),
        boundary = entry,
        requestedAtMs = 100L,
        expectedRevision = 0L,
    )

    // 列の先頭が待つ個体だけが通り、列の後ろの個体は空いていても列の後ろで待つことを確認する
    @Test
    fun onlyQueueHeadMayPass() {
        val queue = WaitingLedger(graph)
        queue.enqueue(sidewalk.id, EntityId(1L), crosswalk.id, 0L)
        val decision = BoundaryResolver().decide(requestOf(2L), mapOf(EntityId(2L) to waitingHere()), CapacityLedger(graph), true, queue)
        assertEquals(emptySet<EntityId>(), decision.allowed)
        assertEquals(WaitReason.QUEUE_BEHIND, decision.waiting[EntityId(2L)])
    }

    // 容量待ちの個体がIDの昇順で列の末尾に入り、承認された個体は列の先頭になければ列を変えないことを確認する
    @Test
    fun capacityFullIdsJoinQueueInIdOrder() {
        val queue = WaitingLedger(graph)
        val ids = longArrayOf(1L, 2L, 3L, 4L, 5L)
        val placements = ids.associate { EntityId(it) to waitingHere() }
        val decision = BoundaryResolver().decide(requestOf(*ids), placements, CapacityLedger(graph), true, queue)
        val admitted = BoundaryQueueSync().settle(entry, decision, queue, 100L)
        assertEquals(setOf(EntityId(1L), EntityId(2L), EntityId(3L)), admitted.toSet())
        assertEquals(2, queue.waitingCount(sidewalk.id))
        assertEquals(EntityId(4L), queue.headOf(sidewalk.id))
    }

    // 承認された先頭は列から外れ、次の先頭の停止時刻がその時刻になることを確認する
    @Test
    fun admittedHeadLeavesQueue() {
        val queue = WaitingLedger(graph)
        queue.enqueue(sidewalk.id, EntityId(1L), crosswalk.id, 0L)
        queue.enqueue(sidewalk.id, EntityId(2L), crosswalk.id, 10L)
        val decision = BoundaryResolver().decide(requestOf(1L), mapOf(EntityId(1L) to waitingHere()), CapacityLedger(graph), true, queue)
        assertEquals(listOf(EntityId(1L)), BoundaryQueueSync().settle(entry, decision, queue, 200L))
        assertEquals(EntityId(2L), queue.headOf(sidewalk.id))
        assertEquals(mapOf(sidewalk.id to 200L), queue.stalledSince())
    }

    // 列の後ろの個体が承認された判定は、台帳を変えずに拒否することを確認する
    @Test
    fun allowedBehindHeadIsRejected() {
        val queue = WaitingLedger(graph)
        queue.enqueue(sidewalk.id, EntityId(1L), crosswalk.id, 0L)
        queue.enqueue(sidewalk.id, EntityId(2L), crosswalk.id, 10L)
        val forged = MoveDecision(
            setOf(EntityId(2L), EntityId(3L)), setOf(EntityId(2L)), emptyMap(),
            mapOf(EntityId(3L) to WaitReason.CAPACITY_FULL), emptyMap(),
        )
        assertThrows(IllegalArgumentException::class.java) { BoundaryQueueSync().settle(entry, forged, queue, 200L) }
        assertEquals(EntityId(1L), queue.headOf(sidewalk.id))
        assertEquals(2, queue.waitingCount(sidewalk.id))
    }

    // 先頭が世界から無効になった判定では、先頭を列から外し、後ろの個体が先頭になることを確認する
    @Test
    fun invalidHeadLeavesQueueSoOthersAreNotStuck() {
        val queue = WaitingLedger(graph)
        queue.enqueue(sidewalk.id, EntityId(1L), crosswalk.id, 0L)
        queue.enqueue(sidewalk.id, EntityId(2L), crosswalk.id, 10L)
        val decision = MoveDecision(setOf(EntityId(1L)), emptySet(), emptyMap(), emptyMap(), mapOf(EntityId(1L) to "存在しないID"))
        BoundaryQueueSync().settle(entry, decision, queue, 200L)
        assertEquals(EntityId(2L), queue.headOf(sidewalk.id))
    }
}
