package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.BuildingId
import com.tomiya.citybuilder.process.BuildingLifecycle
import com.tomiya.citybuilder.process.CellPos
import com.tomiya.citybuilder.process.CitizenId
import com.tomiya.citybuilder.process.CityLayout
import com.tomiya.citybuilder.process.CommercialDemand
import com.tomiya.citybuilder.process.GoodCategory
import com.tomiya.citybuilder.process.InventoryLedger
import com.tomiya.citybuilder.process.EventQueue
import com.tomiya.citybuilder.process.HouseholdId
import com.tomiya.citybuilder.process.HouseholdRegistry
import com.tomiya.citybuilder.process.PlotId
import com.tomiya.citybuilder.process.PlotRect
import com.tomiya.citybuilder.process.ResidentialDemand
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.process.TerrainGrid
import com.tomiya.citybuilder.process.ZoneUse
import com.tomiya.citybuilder.process.ZoningMap
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// 統計の表示が、建物・住民・世帯の件数を正しく数えることを確認する
final class CityStatisticsViewTest {

    @Test
    fun countsBuildingsResidentsAndHouseholds() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 100L, 2)
        queue.popNext()?.let { lifecycle.handleEvent(it) }
        lifecycle.assignResident(BuildingId(1L), CitizenId(7L))
        val households = HouseholdRegistry()
        households.create(HouseholdId(1L))
        households.addMember(HouseholdId(1L), CitizenId(7L))
        val demand = com.tomiya.citybuilder.process.DemandReport(lifecycle, jobsPerBuilding = 5)
        val text = CityStatisticsView(lifecycle, households, demand, com.tomiya.citybuilder.process.Treasury(900L)).render()
        assertEquals(
            listOf(
                "住宅: 稼働 1 / 建設中 0 / 撤去中 0 / 空室 0 / 放棄 0",
                "商業: 稼働 0 / 建設中 0 / 撤去中 0 / 空室 0 / 放棄 0",
                "工業: 稼働 0 / 建設中 0 / 撤去中 0 / 空室 0 / 放棄 0",
                "オフィス: 稼働 0 / 建設中 0 / 撤去中 0 / 空室 0 / 放棄 0",
                "学校: 稼働 0 / 建設中 0 / 撤去中 0 / 空室 0 / 放棄 0",
                "住民: 1 人",
                "世帯: 1 世帯",
                "住宅の空き: 1 戸",
                "雇用: 0 人分",
                "資金: 900",
            ),
            text.lines(),
        )
    }

    @Test
    fun showsResidentialDemandLineWhenGiven() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 100L, 2)
        queue.popNext()?.let { lifecycle.handleEvent(it) }
        val demand = com.tomiya.citybuilder.process.DemandReport(lifecycle, jobsPerBuilding = 5)
        val model = ResidentialDemand(inflow = com.tomiya.citybuilder.process.InflowTarget(baseArrivals = 3L, jobsPullPercent = 0, satisfactionPercent = 100, taxBurdenPercent = 0), scale = 1L, attractivenessPercent = 100, affordabilityPercent = 100)
        val text = CityStatisticsView(
            lifecycle,
            HouseholdRegistry(),
            demand,
            com.tomiya.citybuilder.process.Treasury(0L),
            model,
        ).render()
        // 空き2戸に対し希望3件なので不足と表示する
        assertEquals(
            "住宅の需要: ${model.bar(demand)} / 100（住宅が不足しています）",
            text.lines().last(),
        )
    }

    // 商業の需要を渡すと、商品ごとの行が出ることを確認する（住民0人で需要0、店舗が多い）
    @Test
    fun showsCommercialDemandLinesWhenGiven() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, ZoningMap(), SimulationClock(), 1_000L)
        val demand = com.tomiya.citybuilder.process.DemandReport(lifecycle, jobsPerBuilding = 5)
        val commercial = CommercialDemand(lifecycle, InventoryLedger(), storeSlotUnits = 2L, perResidentPurchase = 0L, scale = 10L, attractivenessPercent = 100, affordabilityPercent = 100)
        val lines = CityStatisticsView(lifecycle, HouseholdRegistry(), demand, com.tomiya.citybuilder.process.Treasury(0L), commercial = commercial).render().lines()
        // 商品は五つ（食料・日用品・建材・燃料・工業素材）の順に、最後の五行に並ぶ
        assertEquals("商業の需要（食料）: 0 / 100（店舗が多いです）", lines[lines.size - 5])
        assertEquals("商業の需要（日用品）: 0 / 100（店舗が多いです）", lines[lines.size - 4])
        assertEquals("商業の需要（工業素材）: 0 / 100（店舗が多いです）", lines.last())
    }
}
