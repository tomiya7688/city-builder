package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId
import com.tomiya.citybuilder.shared.EntityRecord
import com.tomiya.citybuilder.shared.EventRecord
import com.tomiya.citybuilder.shared.WorldSnapshot
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 保存値からの復元が、時刻の逆行や矛盾した予約を受け入れないことを確認する
final class WorldSnapshotterTest {

    // 時刻より前の予約を含む保存値は復元を拒否することを確認する
    @Test
    fun restoreRejectsEventBeforeSnapshotTick() {
        val snapshot = WorldSnapshot(
            tick = 5_000L,
            entities = listOf(EntityRecord(1L, 1L, 0L, 1L)),
            nextSequence = 2L,
            lastPopped = null,
            instantPopCount = 0,
            events = listOf(EventRecord(1_000L, 0, 10, 0L, 7L)),
        )
        assertThrows(IllegalArgumentException::class.java) { WorldSnapshotter().restore(snapshot) }
    }

    // 直前の取り出しが現在時刻より後の保存値は復元を拒否することを確認する
    @Test
    fun restoreRejectsLastPoppedAfterTick() {
        val snapshot = WorldSnapshot(
            tick = 1_000L,
            entities = emptyList(),
            nextSequence = 2L,
            lastPopped = EventRecord(2_000L, 0, 10, 0L, 7L),
            instantPopCount = 1,
            events = emptyList(),
        )
        assertThrows(IllegalArgumentException::class.java) { WorldSnapshotter().restore(snapshot) }
    }

    // 正しい保存値は、個体と時刻を失わずに復元できることを確認する
    @Test
    fun restoreKeepsEntitiesAndTick() {
        val registry = GroupRegistry()
        registry.register(EntityId(1L), GroupKey(3L, 0L, 1L))
        val clock = SimulationClock(4_000L)
        val snapshot = WorldSnapshotter().capture(clock, registry, EventQueue())
        val restored = WorldSnapshotter().restore(snapshot)
        assertEquals(4_000L, restored.clock.tick)
        assertEquals(GroupKey(3L, 0L, 1L), restored.registry.keyOf(EntityId(1L)))
    }

    // 64bit整数でない内容の予約（到達予約など）を含む状態は、保存を例外で止めることを確認する
    @Test
    fun captureRefusesNonIntegerPayloads() {
        val queue = EventQueue()
        queue.schedule(1_000L, 0, EventPhase.MOVE_COMPLETE, EntityId(1L))
        assertThrows(IllegalArgumentException::class.java) {
            WorldSnapshotter().capture(SimulationClock(), GroupRegistry(), queue)
        }
    }
}
