package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// オフィスの就業の不足が、教育を受けた住民の数から営業中のオフィスの就業枠を引いて求まることを確認する
final class OfficeDemandTest {

    // 住民2人・教育50%（需要1）、営業中のオフィス0棟なら不足1で人材が不足していることを確認する
    @Test
    fun educatedResidentsAreTheDemandAndOfficesAreTheSupply() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 10L, 2)
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        lifecycle.assignResident(BuildingId(1L), CitizenId(1L))
        lifecycle.assignResident(BuildingId(1L), CitizenId(2L))
        val model = OfficeDemand(lifecycle, educatedPercent = 50, jobsPerOffice = 4L, scale = 10L, attractivenessPercent = 100, affordabilityPercent = 100)
        assertEquals(1L, model.shortage())
        assertEquals("就業の人材が不足しています", model.reason())
        assertEquals(10, model.bar())
    }

    // 割合が0〜100の外なら拒否することを確認する
    @Test
    fun rejectsPercentOutOfRange() {
        val lifecycle = BuildingLifecycle(EventQueue(), CityLayout(TerrainGrid(10, 10, emptySet())), ZoningMap(), SimulationClock(), 1_000L)
        assertThrows(IllegalArgumentException::class.java) {
            OfficeDemand(lifecycle, educatedPercent = 101, jobsPerOffice = 1L, scale = 1L, attractivenessPercent = 100, affordabilityPercent = 100)
        }
    }
}
