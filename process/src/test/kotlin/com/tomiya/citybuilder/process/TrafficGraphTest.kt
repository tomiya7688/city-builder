package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// TrafficGraph の構成検査と有向の到達性を確認する（TRAFFIC_VERTICAL_SLICE §1 の最小グラフ）
final class TrafficGraphTest {

    private val sidewalkA = Segment(SegmentId(1L), lengthMm = 10_000L, capacity = 50)
    private val crosswalkX = Segment(SegmentId(2L), lengthMm = 12_000L, capacity = 20)
    private val sidewalkB = Segment(SegmentId(3L), lengthMm = 10_000L, capacity = 50)
    private val roadR = Segment(SegmentId(4L), lengthMm = 30_000L, capacity = 5)
    private val roadS = Segment(SegmentId(5L), lengthMm = 30_000L, capacity = 5)
    private val zoneC = ConflictZoneId(1L)

    // 最小グラフ（歩道A→横断X→歩道B、車道R→S は横断と競合領域Cを共有）を組み立てる
    private fun sampleGraph(): TrafficGraph = TrafficGraph.create(
        segments = listOf(sidewalkA, crosswalkX, sidewalkB, roadR, roadS),
        boundaries = listOf(
            Boundary(BoundaryId(10L), sidewalkA.id, crosswalkX.id, conflictZone = zoneC),
            Boundary(BoundaryId(11L), crosswalkX.id, sidewalkB.id, conflictZone = zoneC),
            Boundary(BoundaryId(12L), roadR.id, roadS.id, conflictZone = zoneC),
        ),
        zones = setOf(zoneC),
    )

    // 移動時間が速度で切り上げられ、同じ入力で同じ結果になることを確認する
    @Test
    fun travelTimeRoundsUpDeterministically() {
        // 10000mm ÷ 3000mm/s = 3333.33ms → 3334ms
        assertEquals(3334L, sidewalkA.travelTimeMs(3_000L))
        // 割り切れる場合は切り上げで増えない（12000mm ÷ 1000mm/s = 12000ms）
        assertEquals(12_000L, crosswalkX.travelTimeMs(1_000L))
    }

    // 区間の長さ・容量・速度の不正を拒否することを確認する
    @Test
    fun rejectsInvalidSegmentValues() {
        assertThrows(IllegalArgumentException::class.java) { Segment(SegmentId(9L), 0L, 1) }
        assertThrows(IllegalArgumentException::class.java) { Segment(SegmentId(9L), 10L, 0) }
        assertThrows(IllegalArgumentException::class.java) { sidewalkA.travelTimeMs(0L) }
    }

    // 区間IDの重複を拒否することを確認する
    @Test
    fun rejectsDuplicateSegmentId() {
        assertThrows(IllegalArgumentException::class.java) {
            TrafficGraph.create(listOf(sidewalkA, sidewalkA.copy(lengthMm = 5L)), emptyList(), emptySet())
        }
    }

    // 存在しない端点や未登録の競合領域を含む境界を拒否することを確認する
    @Test
    fun rejectsBoundaryWithMissingEndpointOrZone() {
        assertThrows(IllegalArgumentException::class.java) {
            TrafficGraph.create(
                listOf(sidewalkA),
                listOf(Boundary(BoundaryId(1L), sidewalkA.id, SegmentId(99L), null)),
                emptySet(),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            TrafficGraph.create(
                listOf(sidewalkA, crosswalkX),
                listOf(Boundary(BoundaryId(1L), sidewalkA.id, crosswalkX.id, ConflictZoneId(7L))),
                emptySet(),
            )
        }
    }

    // 同じ区間への自己ループを拒否することを確認する
    @Test
    fun rejectsSelfLoopBoundary() {
        assertThrows(IllegalArgumentException::class.java) {
            Boundary(BoundaryId(1L), sidewalkA.id, sidewalkA.id, null)
        }
    }

    // 境界は有向で、歩道Aから歩道Bへは到達でき、逆向きはできないことを確認する
    @Test
    fun reachabilityRespectsDirection() {
        val graph = sampleGraph()
        assertEquals(setOf(sidewalkA.id, crosswalkX.id, sidewalkB.id), graph.reachableFrom(sidewalkA.id))
        assertEquals(setOf(sidewalkB.id), graph.reachableFrom(sidewalkB.id))
        assertFalse(graph.reachableFrom(sidewalkB.id).contains(sidewalkA.id))
    }

    // 出発区間から出る境界と、その競合領域が正しく引けることを確認する
    @Test
    fun boundariesFromReturnsOutgoingWithZone() {
        val graph = sampleGraph()
        val fromR = graph.boundariesFrom(roadR.id)
        assertEquals(1, fromR.size)
        assertEquals(zoneC, fromR.single().conflictZone)
        assertTrue(graph.boundariesFrom(roadS.id).isEmpty())
        assertEquals(crosswalkX, graph.segment(crosswalkX.id))
        assertEquals(null, graph.segment(SegmentId(99L)))
    }
}
