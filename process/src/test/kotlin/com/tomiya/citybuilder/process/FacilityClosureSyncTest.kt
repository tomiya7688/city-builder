package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 用途の稼働中の建物の有無から、店舗と職場の閉鎖が決まることを確認する
final class FacilityClosureSyncTest {

    // 敷地1に指定の用途を置き、稼働まで進める
    private fun lifecycleWith(use: ZoneUse): BuildingLifecycle {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), use)
        val queue = EventQueue()
        return BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L).also { lifecycle ->
            lifecycle.start(BuildingId(1L), PlotId(1L), use, 0L, 10L, 0)
            while (true) {
                val event = queue.popNext() ?: break
                lifecycle.handleEvent(event)
            }
        }
    }

    // 店舗が無ければ店舗は閉鎖し、商業の建物があれば開くことを確認する
    @Test
    fun shopClosesWithoutCommercialBuilding() {
        val none = FacilityClosureSync(lifecycleWith(ZoneUse.OFFICE)).closures()
        assertFalse(none.isOpen(ActivityKind.SHOP))
        assertFalse(none.isOpen(ActivityKind.WORK).not())
        val withShop = FacilityClosureSync(lifecycleWith(ZoneUse.COMMERCIAL)).closures()
        assertTrue(withShop.isOpen(ActivityKind.SHOP))
        assertFalse(withShop.isOpen(ActivityKind.WORK))
    }

    // 職場は工業かオフィスのどちらかが稼働していれば開き、学校は閉鎖しないことを確認する
    @Test
    fun workAndSchoolRules() {
        val industrial = FacilityClosureSync(lifecycleWith(ZoneUse.INDUSTRIAL)).closures()
        assertTrue(industrial.isOpen(ActivityKind.WORK))
        assertTrue(industrial.isOpen(ActivityKind.SCHOOL))
    }
}
