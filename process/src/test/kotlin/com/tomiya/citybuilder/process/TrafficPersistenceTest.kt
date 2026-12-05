package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 交通の世界を保存して復元すると、状態が一致し、次の一歩の結果も同じになることを確認する
final class TrafficPersistenceTest {

    private val a = Segment(SegmentId(1L), 10_000L, capacity = 5)
    private val b = Segment(SegmentId(2L), 10_000L, capacity = 1)
    private val ab = Boundary(BoundaryId(10L), a.id, b.id, conflictZone = ConflictZoneId(4L))
    private val graph = TrafficGraph.create(listOf(a, b), listOf(ab), setOf(ConflictZoneId(4L)))

    /*
    {
      "責務": { "worldWithTraffic": "容量1の区間へ二人が並んだ交通の世界を作る（テストの準備）" },
      "戻り値": { "world": "交通の世界" }
    }
    */
    private fun worldWithTraffic(): TrafficWorld {
        val world = TrafficWorld(graph)
        world.place(EntityId(1L), EntityPlacement(a.id, MoveState.WAITING_AT_BOUNDARY, 0L))
        world.place(EntityId(2L), EntityPlacement(a.id, MoveState.WAITING_AT_BOUNDARY, 0L))
        world.tick(listOf(MoveRequest(1L, setOf(EntityId(1L), EntityId(2L)), ab, 0L, 0L)), emptySet(), { true }, 100L, 1_000L)
        return world
    }

    // 保存と復元で状態が一致し、同じ次の一歩を行うと同じ結果になることを確認する
    @Test
    fun trafficWorldSurvivesSaveAndRestore() {
        val original = worldWithTraffic()
        val parts = WorldParts.empty(SimulationClock(), GroupRegistry(), EventQueue(), TerrainGrid(20, 20, emptySet()))
        val snapshot = WorldSnapshotter().capture(parts, traffic = original)
        val restored = WorldSnapshotter().restoreTraffic(snapshot, graph)
        assertEquals(original.state(), restored.state())
        val first = original.tick(emptyList(), setOf(EntityId(1L)), { true }, 200L, 1_000L)
        val second = restored.tick(emptyList(), setOf(EntityId(1L)), { true }, 200L, 1_000L)
        assertEquals(first, second)
        assertEquals(original.state(), restored.state())
        assertEquals(original.placementOf(EntityId(2L)), restored.placementOf(EntityId(2L)))
    }

    // 所属の無い個体に入った競合領域があれば、復元を拒否することを確認する
    @Test
    fun restoreRejectsEnteredWithoutPlacement() {
        val state = worldWithTraffic().state().copy(placements = emptyMap())
        val world = TrafficWorld(graph)
        assertThrows(IllegalArgumentException::class.java) { world.load(state) }
    }
}
