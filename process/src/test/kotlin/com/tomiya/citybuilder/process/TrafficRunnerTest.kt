package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 外側の時間の進行が、消えた個体の検出と交通の世界の一歩を一貫して行うことを確認する
final class TrafficRunnerTest {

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

    /*
    {
      "責務": { "idsOf": "個体IDの集合を作る（テストの準備）" },
      "引数": { "ids": "個体ID" },
      "戻り値": { "ids": "個体ID集合" }
    }
    */
    private fun idsOf(vararg ids: Long): Set<EntityId> = ids.map { EntityId(it) }.toSet()

    // 存在の一覧に無い個体は消えたとみなされ、所属・占有・待機列から外れることを確認する
    @Test
    fun absentEntityIsDetectedAsVanishedAndReleased() {
        val world = TrafficWorld(graph)
        val runner = TrafficRunner(world, TrafficClock(100L), thresholdMs = 1_000L)
        world.place(EntityId(1L), EntityPlacement(a.id, MoveState.WAITING_AT_BOUNDARY, 0L))
        world.place(EntityId(2L), EntityPlacement(a.id, MoveState.WAITING_AT_BOUNDARY, 0L))
        runner.stepOnce(listOf(requestFor(1L, 2L)), idsOf(1L, 2L), { true })
        val second = runner.stepOnce(listOf(requestFor(2L)), idsOf(2L), { true })
        assertEquals(setOf(EntityId(1L)), second.vanished)
        assertNull(world.placementOf(EntityId(1L)))
        assertEquals(200L, second.nowMs)
    }

    // 存在の一覧に、世界に登録の無い個体があっても無視され、拒否されないことを確認する
    @Test
    fun unknownPresentIdIsIgnored() {
        val world = TrafficWorld(graph)
        val runner = TrafficRunner(world, TrafficClock(100L), thresholdMs = 1_000L)
        world.place(EntityId(1L), EntityPlacement(a.id, MoveState.ON_SEGMENT, 0L))
        val outcome = runner.stepOnce(emptyList(), idsOf(1L, 99L), { true })
        assertEquals(emptySet<EntityId>(), outcome.vanished)
        assertEquals(a.id, world.placementOf(EntityId(1L))!!.segment)
    }

    // 時刻は一歩ごとに刻みの分だけ進み、溢れる時は拒否されることを確認する
    @Test
    fun clockAdvancesByStepAndRejectsOverflow() {
        val clock = TrafficClock(250L)
        assertEquals(0L, clock.now())
        assertEquals(250L, clock.advance())
        assertEquals(500L, clock.advance())
        assertThrows(IllegalArgumentException::class.java) { TrafficClock(0L) }
        val near = TrafficClock(Long.MAX_VALUE)
        near.advance()
        assertThrows(IllegalArgumentException::class.java) { near.advance() }
    }

    // 循環ができて閾値以上止まると、方針が選んだ個体が列から外れ、所属は変わらないことを確認する
    @Test
    fun gridlockIsResolvedByReleasingOneVictimFromQueue() {
        val x = Segment(SegmentId(4L), 10_000L, capacity = 1)
        val y = Segment(SegmentId(5L), 10_000L, capacity = 1)
        val xy = Boundary(BoundaryId(20L), x.id, y.id, conflictZone = null)
        val yx = Boundary(BoundaryId(21L), y.id, x.id, conflictZone = null)
        val cyc = TrafficGraph.create(listOf(x, y), listOf(xy, yx), emptySet())
        val world = TrafficWorld(cyc)
        val runner = TrafficRunner(world, TrafficClock(100L), thresholdMs = 50L)
        world.place(EntityId(1L), EntityPlacement(x.id, MoveState.WAITING_AT_BOUNDARY, 0L))
        world.place(EntityId(2L), EntityPlacement(y.id, MoveState.WAITING_AT_BOUNDARY, 0L))
        val requests = listOf(
            MoveRequest(1L, setOf(EntityId(1L)), xy, 0L, 0L),
            MoveRequest(2L, setOf(EntityId(2L)), yx, 0L, 0L),
        )
        val first = runner.stepOnce(requests, idsOf(1L, 2L), { true })
        assertEquals(emptySet<EntityId>(), first.released)
        val second = runner.stepOnce(requests, idsOf(1L, 2L), { true })
        assertEquals(setOf(EntityId(1L)), second.released)
        assertEquals(x.id, world.placementOf(EntityId(1L))!!.segment)
    }

    // 閾値が正でないと拒否されることを確認する
    @Test
    fun nonPositiveThresholdIsRejected() {
        val world = TrafficWorld(graph)
        assertThrows(IllegalArgumentException::class.java) { TrafficRunner(world, TrafficClock(100L), thresholdMs = 0L) }
    }
}
