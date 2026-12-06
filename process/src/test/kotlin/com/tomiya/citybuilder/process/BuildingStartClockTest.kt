package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 建設の開始時刻が現在時刻より前なら拒否し、何も変えないことを確認する
final class BuildingStartClockTest {

    // 敷地1を用途の指定つきで用意し、建物はまだ無いライフサイクルを作る
    private fun lifecycle(clock: SimulationClock): BuildingLifecycle {
        val layout = CityLayout(TerrainGrid(30, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(20, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.OFFICE)
        return BuildingLifecycle(EventQueue(), layout, zoning, clock, 1_000L)
    }

    // 現在時刻より前の時刻から建設を始めると拒否され、建物も予定も作られないことを確認する
    @Test
    fun constructionCannotStartBeforeTheClock() {
        val clock = SimulationClock(startTick = 100L)
        val lifecycle = lifecycle(clock)
        assertThrows(IllegalArgumentException::class.java) {
            lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.OFFICE, nowMs = 99L, durationMs = 10L, capacity = 0)
        }
        assertNull(lifecycle.buildingOf(BuildingId(1L)))
        // 現在時刻ちょうどからの建設は受け付ける
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.OFFICE, nowMs = 100L, durationMs = 10L, capacity = 0)
        assertEquals(BuildingState.UNDER_CONSTRUCTION, lifecycle.buildingOf(BuildingId(1L))?.state)
    }
}
