package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId
import com.tomiya.citybuilder.shared.WaitRecord
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// 待機列が保存の行に書き出され、復元後も列の順と先頭の停止時刻が残ることを確認する
final class WaitingSnapshotTest {

    // 待機列の保存と復元が往復すると、待機の行と列の状態が一致することを確認する
    @Test
    fun waitingQueueSurvivesSaveAndRestore() {
        val segments = listOf(Segment(SegmentId(1L), 10_000L, capacity = 5), Segment(SegmentId(2L), 12_000L, capacity = 5))
        val graph = TrafficGraph.create(segments, emptyList(), emptySet())
        val parts = WorldParts.empty(SimulationClock(), GroupRegistry(), EventQueue(), TerrainGrid(20, 20, emptySet()))
        val waiting = WaitingLedger(graph)
        waiting.enqueue(SegmentId(1L), EntityId(7L), SegmentId(2L), 100L)
        waiting.enqueue(SegmentId(1L), EntityId(8L), SegmentId(2L), 150L)
        val snapshot = WorldSnapshotter().capture(parts, null, null, waiting)
        assertEquals(listOf(WaitRecord(1L, 7L, 2L, 100L, 100L), WaitRecord(1L, 8L, 2L, 150L, 100L)), snapshot.waiting)
        val restored = WorldSnapshotter().restoreWaiting(snapshot, graph)
        assertEquals(EntityId(7L), restored.headOf(SegmentId(1L)))
        assertEquals(2, restored.waitingCount(SegmentId(1L)))
        assertEquals(mapOf(SegmentId(1L) to 100L), restored.stalledSince())
    }
}
