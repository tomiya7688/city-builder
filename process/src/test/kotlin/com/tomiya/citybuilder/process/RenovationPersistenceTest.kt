package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.WorldSnapshot
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// 改修中の建物が保存と復元で改修中のまま戻り、終わりの予定も残ることを確認する
final class RenovationPersistenceTest {

    // 改修中の建物を一つ持つ世界を作り、保存して戻す
    @Test
    fun renovatingBuildingSurvivesRoundTrip() {
        val clock = SimulationClock()
        val parts = WorldParts.empty(clock, GroupRegistry(), EventQueue(), TerrainGrid(20, 20, emptySet()))
        parts.layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        parts.layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        parts.zoning.setZone(PlotId(1L), ZoneUse.OFFICE)
        parts.lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.OFFICE, 0L, 10L, 0)
        while (true) {
            val event = parts.queue.popNext() ?: break
            parts.lifecycle.handleEvent(event)
        }
        // 時計を改修の開始時刻まで進めてから改修を始める（保存は現在時刻と取り出し済みの予約の整合を検査する）
        clock.advanceTo(100L)
        parts.lifecycle.beginRenovation(BuildingId(1L), nowMs = 100L, durationMs = 50L)
        val snapshot: WorldSnapshot = WorldSnapshotter().capture(parts)
        assertEquals(BuildingState.RENOVATING.ordinal, snapshot.buildings.single().state)
        val restored = WorldSnapshotter().restore(snapshot, parts.graph)
        val building = restored.lifecycle.buildingOf(BuildingId(1L))
        assertEquals(BuildingState.RENOVATING, building?.state)
        assertEquals(150L, building?.endsAtMs)
    }
}
