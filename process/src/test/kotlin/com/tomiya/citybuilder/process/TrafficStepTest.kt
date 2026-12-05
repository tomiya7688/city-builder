package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 時間の一歩が境界を決まった順に通し、循環を閾値の後に報告することを確認する
final class TrafficStepTest {

    private val a = Segment(SegmentId(1L), 10_000L, capacity = 5)
    private val b = Segment(SegmentId(2L), 10_000L, capacity = 5)
    private val c = Segment(SegmentId(3L), 10_000L, capacity = 5)
    private val ab = Boundary(BoundaryId(10L), a.id, b.id, conflictZone = null)
    private val bc = Boundary(BoundaryId(11L), b.id, c.id, conflictZone = null)
    private val graph = TrafficGraph.create(listOf(a, b, c), listOf(ab, bc), emptySet())

    /*
    {
      "責務": { "occupiedLedger": "出発区間 a に一人居る容量台帳を作る（テストの準備）" },
      "戻り値": { "ledger": "容量台帳" }
    }
    */
    private fun occupiedLedger(): CapacityLedger = CapacityLedger(graph).also { it.occupyWithoutZone(a.id, 2) }

    /*
    {
      "責務": { "request": "境界の移動要求を作る（テストの準備）" },
      "引数": { "boundary": "境界", "ids": "対象の個体ID", "revision": "期待する版" },
      "戻り値": { "request": "移動要求" }
    }
    */
    private fun request(boundary: Boundary, vararg ids: Long, revision: Long = 0L) = MoveRequest(
        requestId = boundary.id.raw, entityIds = ids.map { EntityId(it) }.toSet(), boundary = boundary,
        requestedAtMs = 100L, expectedRevision = revision,
    )

    // 同じ一歩で、ある境界を通った個体が次の境界の入力として新しい所属で判定されることを確認する
    @Test
    fun laterBoundaryUsesPlacementMovedByEarlierBoundary() {
        val placements = mapOf(EntityId(1L) to EntityPlacement(a.id, MoveState.WAITING_AT_BOUNDARY, 0L))
        val result = TrafficStep().run(
            listOf(request(ab, 1L)), placements, occupiedLedger(), WaitingLedger(graph), { true }, 100L, 1_000L,
        )
        assertEquals(EntityPlacement(b.id, MoveState.ON_SEGMENT, 1L), result.updates[EntityId(1L)])
        assertTrue(result.gridlocks.isEmpty())
    }

    // 要求は境界IDの昇順に処理され、同じ入力は同じ結果になることを確認する
    @Test
    fun requestsAreProcessedInBoundaryOrder() {
        val placements = mapOf(EntityId(1L) to EntityPlacement(a.id, MoveState.WAITING_AT_BOUNDARY, 0L))
        val step = TrafficStep()
        val first = step.run(listOf(request(bc, 1L), request(ab, 1L)), placements, occupiedLedger(), WaitingLedger(graph), { true }, 100L, 1_000L)
        val second = step.run(listOf(request(ab, 1L), request(bc, 1L)), placements, occupiedLedger(), WaitingLedger(graph), { true }, 100L, 1_000L)
        assertEquals(first, second)
    }

    // 同じ境界の要求が二つあれば拒否することを確認する
    @Test
    fun duplicateBoundaryRequestIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            TrafficStep().run(listOf(request(ab, 1L), request(ab, 2L)), emptyMap(), CapacityLedger(graph), WaitingLedger(graph), { true }, 100L, 1_000L)
        }
    }

    // 待機列の円環が閾値以上止まると、一歩の結果に循環として報告されることを確認する
    @Test
    fun stalledRingIsReportedInStepResult() {
        val queue = WaitingLedger(graph)
        queue.enqueue(a.id, EntityId(10L), b.id, 0L)
        queue.enqueue(b.id, EntityId(20L), a.id, 0L)
        val early = TrafficStep().run(emptyList(), emptyMap(), CapacityLedger(graph), queue, { true }, 500L, 1_000L)
        assertTrue(early.gridlocks.isEmpty())
        val late = TrafficStep().run(emptyList(), emptyMap(), CapacityLedger(graph), queue, { true }, 1_000L, 1_000L)
        assertEquals(listOf(Gridlock(listOf(a.id, b.id))), late.gridlocks)
    }
}
