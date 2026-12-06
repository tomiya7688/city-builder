package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// 税収が稼働中の住宅の住民と、稼働中の非住宅の棟数から求まることを確認する（維持費は私有の建物に課さない）
final class FiscalPeriodTest {

    // 住民税は稼働中の住宅の住民から、事業税は稼働中の非住宅から入り、建設中と空室は数えないことを確認する
    @Test
    fun taxesCountOnlyOperatingResidentsAndBusinesses() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        layout.placePlot(PlotId(2L), PlotRect(CellPos(7, 6), 2, 2))
        layout.placePlot(PlotId(3L), PlotRect(CellPos(3, 3), 2, 2))
        layout.placePlot(PlotId(4L), PlotRect(CellPos(7, 3), 2, 2))
        layout.placePlot(PlotId(5L), PlotRect(CellPos(0, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        zoning.setZone(PlotId(2L), ZoneUse.OFFICE)
        zoning.setZone(PlotId(3L), ZoneUse.RESIDENTIAL)
        zoning.setZone(PlotId(4L), ZoneUse.OFFICE)
        zoning.setZone(PlotId(5L), ZoneUse.RESIDENTIAL)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        // 稼働する建物（住宅1・事務所2）と、空室になる住宅5
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 10L, 2)
        lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.OFFICE, 0L, 10L, 0)
        lifecycle.start(BuildingId(5L), PlotId(5L), ZoneUse.RESIDENTIAL, 0L, 10L, 1)
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        lifecycle.assignResident(BuildingId(1L), CitizenId(7L))
        lifecycle.assignResident(BuildingId(1L), CitizenId(8L))
        lifecycle.assignResident(BuildingId(5L), CitizenId(9L))
        lifecycle.removeResident(BuildingId(5L), CitizenId(9L))
        // 建設中の住宅と事務所は、完成するまで数えない
        lifecycle.start(BuildingId(3L), PlotId(3L), ZoneUse.RESIDENTIAL, 0L, 10_000L, 2)
        lifecycle.start(BuildingId(4L), PlotId(4L), ZoneUse.OFFICE, 0L, 10_000L, 0)
        val treasury = Treasury(0L)
        // 住民税 2人×20 = 40、事業税 1棟×30 = 30（住宅は事業税の対象外、空室と建設中は対象外）
        FiscalPeriod(lifecycle, treasury, taxPerResident = 20L, businessTaxPerBuilding = 30L).apply(1L)
        assertEquals(70L, treasury.balance())
    }
}
