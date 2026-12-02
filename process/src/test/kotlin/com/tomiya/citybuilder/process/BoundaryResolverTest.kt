package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// MoveRequest の判定（Allowed / Transition / Wait / Invalid）と容量台帳の原子的な確定を確認する（RUNTIME_PROTOCOL §4）
final class BoundaryResolverTest {

    private val sidewalkA = Segment(SegmentId(1L), 10_000L, capacity = 50)
    private val crosswalkX = Segment(SegmentId(2L), 12_000L, capacity = 3)
    private val zoneC = ConflictZoneId(1L)
    private val entry = Boundary(BoundaryId(10L), sidewalkA.id, crosswalkX.id, conflictZone = zoneC)
    private val graph = TrafficGraph.create(listOf(sidewalkA, crosswalkX), listOf(entry), setOf(zoneC))

    // 待機中の歩行者を作る（版は既定の0）
    private fun waiting(): EntityPlacement = EntityPlacement(sidewalkA.id, MoveState.WAITING_AT_BOUNDARY, 0L)

    // 対象IDを要求にまとめる
    private fun request(vararg ids: Long): MoveRequest = MoveRequest(
        requestId = 1L,
        entityIds = ids.map { EntityId(it) }.toSet(),
        boundary = entry,
        requestedAtMs = 100L,
        expectedRevision = 0L,
    )

    // 信号が青で空きが足りるとき、空き数の範囲で部分承認し、超えた分は容量待ちになることを確認する（C03 の縮小版）
    @Test
    fun partiallyAllowsUpToFreeCapacity() {
        val ledger = CapacityLedger(graph)
        val req = request(1L, 2L, 3L, 4L, 5L)
        val placements = (1L..5L).associate { EntityId(it) to waiting() }
        val decision = BoundaryResolver().decide(req, placements, ledger, signalGreen = true)
        // 空きは3件。IDの昇順で先頭の3件が承認される
        assertEquals(setOf(EntityId(1L), EntityId(2L), EntityId(3L)), decision.allowed)
        assertEquals(setOf(EntityId(4L), EntityId(5L)), decision.waiting.keys)
        assertTrue(decision.waiting.values.all { it == WaitReason.CAPACITY_FULL })
    }

    // 信号が赤なら誰も承認されず、SIGNAL_RED で待機することを確認する
    @Test
    fun redSignalWaitsEveryone() {
        val decision = BoundaryResolver().decide(
            request(1L, 2L),
            mapOf(EntityId(1L) to waiting(), EntityId(2L) to waiting()),
            CapacityLedger(graph),
            signalGreen = false,
        )
        assertTrue(decision.allowed.isEmpty())
        assertTrue(decision.waiting.values.all { it == WaitReason.SIGNAL_RED })
    }

    // 競合領域が占有されていれば、青でも待機させ、解放後は承認されることを確認する
    @Test
    fun busyConflictZoneWaitsUntilReleased() {
        val ledger = CapacityLedger(graph)
        // 別の横断者が競合領域Cを占有している状態を作る（進入元は別の境界とみなす）
        val other = Boundary(BoundaryId(99L), SegmentId(3L), crosswalkX.id, conflictZone = zoneC)
        ledger.admit(other, 1)
        val busy = BoundaryResolver().decide(request(1L), mapOf(EntityId(1L) to waiting()), ledger, true)
        assertEquals(WaitReason.CONFLICT_ZONE_BUSY, busy.waiting[EntityId(1L)])
        ledger.leave(crosswalkX.id, zoneC, 1)
        val free = BoundaryResolver().decide(request(1L), mapOf(EntityId(1L) to waiting()), ledger, true)
        assertEquals(setOf(EntityId(1L)), free.allowed)
    }

    // 歩道上の個体は容量を占有せずに Transition（境界の手前で待機へ）になることを確認する
    @Test
    fun walkingEntityGoesToTransition() {
        val walking = EntityPlacement(sidewalkA.id, MoveState.ON_SEGMENT, 0L)
        val decision = BoundaryResolver().decide(request(7L), mapOf(EntityId(7L) to walking), CapacityLedger(graph), true)
        assertEquals(MoveState.WAITING_AT_BOUNDARY, decision.transition[EntityId(7L)])
        assertTrue(decision.allowed.isEmpty())
    }

    // 未登録ID・所属違い・古い版は Invalid になり、他のIDの判定へ影響しないことを確認する
    @Test
    fun invalidEntitiesAreIsolated() {
        val wrongSegment = EntityPlacement(SegmentId(42L), MoveState.WAITING_AT_BOUNDARY, 0L)
        val staleRevision = EntityPlacement(sidewalkA.id, MoveState.WAITING_AT_BOUNDARY, 5L)
        val decision = BoundaryResolver().decide(
            request(1L, 2L, 3L, 4L),
            mapOf(EntityId(1L) to waiting(), EntityId(2L) to wrongSegment, EntityId(3L) to staleRevision),
            CapacityLedger(graph),
            true,
        )
        // 4は未登録
        assertEquals(setOf(EntityId(2L), EntityId(3L), EntityId(4L)), decision.invalid.keys)
        assertEquals(setOf(EntityId(1L)), decision.allowed)
    }

    // 承認した結果を台帳に確定すると占有が増え、容量を超える確定は拒否され状態が変わらないことを確認する
    @Test
    fun admitIsAtomicAndRespectsCapacity() {
        val ledger = CapacityLedger(graph)
        ledger.admit(entry, 3)
        assertEquals(0, ledger.freeSlots(crosswalkX.id))
        // 空きが0の状態で追加すると拒否され、占有は3のまま
        assertThrows(IllegalArgumentException::class.java) { ledger.admit(entry, 1) }
        assertEquals(0, ledger.freeSlots(crosswalkX.id))
        // 退出すると空きが戻る
        ledger.leave(crosswalkX.id, zoneC, 3)
        assertEquals(3, ledger.freeSlots(crosswalkX.id))
    }

    // MoveDecision は集合が重なると作れないことを確認する
    @Test
    fun decisionRejectsOverlappingSets() {
        assertThrows(IllegalArgumentException::class.java) {
            MoveDecision(
                requested = setOf(EntityId(1L)),
                allowed = setOf(EntityId(1L)),
                transition = emptyMap(),
                waiting = mapOf(EntityId(1L) to WaitReason.SIGNAL_RED),
                invalid = emptyMap(),
            )
        }
    }
}
