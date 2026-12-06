package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 境界の通行が、列の先頭から順に、容量の範囲で通し、所属と容量と列を一貫して更新することを確認する
final class BoundaryCrossingTest {

    private val sidewalk = Segment(SegmentId(1L), 10_000L, capacity = 50)
    private val crosswalk = Segment(SegmentId(2L), 12_000L, capacity = 3)
    private val entry = Boundary(BoundaryId(10L), sidewalk.id, crosswalk.id, conflictZone = null)
    private val graph = TrafficGraph.create(listOf(sidewalk, crosswalk), listOf(entry), emptySet())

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

    /*
    {
      "責務": { "occupiedLedger": "出発区間に与えた人数が既に居る容量台帳を作る（テストの準備。居る人は通行で出発区間を出る）" },
      "引数": { "count": "出発区間に居る人数" },
      "戻り値": { "ledger": "容量台帳" }
    }
    */
    private fun occupiedLedger(count: Int): CapacityLedger = CapacityLedger(graph).also { it.occupyWithoutZone(sidewalk.id, count) }

    /*
    {
      "責務": { "waitingAt": "出発区間で境界の手前に待つ個体の所属を作る（テストの準備）" },
      "戻り値": { "placement": "待機中の所属" }
    }
    */
    private fun waitingAt(): EntityPlacement = EntityPlacement(sidewalk.id, MoveState.WAITING_AT_BOUNDARY, 0L)

    // 空きがあれば承認された個体は待ち先へ移り、その分だけ容量が減ることを確認する
    @Test
    fun admittedEntitiesMoveToTargetAndUseCapacity() {
        val ledger = occupiedLedger(2)
        val queue = WaitingLedger(graph)
        val placements = mapOf(EntityId(1L) to waitingAt(), EntityId(2L) to waitingAt())
        val result = BoundaryCrossing().cross(requestOf(1L, 2L), placements, ledger, queue, true, 100L)
        assertEquals(EntityPlacement(crosswalk.id, MoveState.ON_SEGMENT, 1L), result.updates[EntityId(1L)])
        assertEquals(EntityPlacement(crosswalk.id, MoveState.ON_SEGMENT, 1L), result.updates[EntityId(2L)])
        assertEquals(1, ledger.freeSlots(crosswalk.id))
        // 承認された二人は出発区間を出たので、出発区間の占有が解放される
        assertEquals(50, ledger.freeSlots(sidewalk.id))
        assertEquals(0, queue.waitingCount(sidewalk.id))
    }

    // 容量が足りない分は列に入り、空いた後の判定では列の先頭から通ることを確認する
    @Test
    fun queueHeadPassesFirstWhenCapacityFrees() {
        val ledger = occupiedLedger(5)
        val queue = WaitingLedger(graph)
        val crossing = BoundaryCrossing()
        val first = (1L..5L).associate { EntityId(it) to waitingAt() }
        crossing.cross(requestOf(1L, 2L, 3L, 4L, 5L), first, ledger, queue, true, 100L)
        assertEquals(EntityId(4L), queue.headOf(sidewalk.id))
        assertEquals(2, queue.waitingCount(sidewalk.id))

        ledger.leave(crosswalk.id, null, 1)
        val second = mapOf(EntityId(4L) to waitingAt(), EntityId(5L) to waitingAt())
        val result = crossing.cross(
            MoveRequest(2L, setOf(EntityId(4L), EntityId(5L)), entry, 200L, 0L),
            second, ledger, queue, true, 200L,
        )
        assertEquals(setOf(EntityId(4L)), result.decision.allowed)
        assertEquals(EntityId(5L), queue.headOf(sidewalk.id))
        assertEquals(0, ledger.freeSlots(crosswalk.id))
    }

    // 信号が赤なら誰も通らず、列にも入らず、理由は信号になることを確認する
    @Test
    fun redSignalAdmitsNobodyAndDoesNotQueue() {
        val ledger = CapacityLedger(graph)
        val queue = WaitingLedger(graph)
        val placements = mapOf(EntityId(1L) to waitingAt())
        val result = BoundaryCrossing().cross(requestOf(1L), placements, ledger, queue, false, 100L)
        assertEquals(WaitReason.SIGNAL_RED, result.decision.waiting[EntityId(1L)])
        assertEquals(0, queue.waitingCount(sidewalk.id))
        assertEquals(3, ledger.freeSlots(crosswalk.id))
        assertTrue(result.updates.isEmpty())
    }

    // 列の先頭が要求に無い間は、後ろの個体が空いていても通らず、列も容量も変わらないことを確認する
    @Test
    fun missingHeadKeepsQueueOrderAndBlocksOthers() {
        val ledger = CapacityLedger(graph)
        val queue = WaitingLedger(graph)
        queue.enqueue(sidewalk.id, EntityId(9L), crosswalk.id, 0L)
        val placements = mapOf(EntityId(1L) to waitingAt())
        // 先頭（9）が要求に無いので、1は列の後ろで待つ。列は変わらない
        BoundaryCrossing().cross(requestOf(1L), placements, ledger, queue, true, 100L)
        assertEquals(EntityId(9L), queue.headOf(sidewalk.id))
        assertEquals(2, queue.waitingCount(sidewalk.id))
        assertEquals(3, ledger.freeSlots(crosswalk.id))
    }
}
