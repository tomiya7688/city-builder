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
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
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
                "建物",
                "住宅  稼働 1",
                "商業  稼働 0",
                "工業  稼働 0",
                "オフィス  稼働 0",
                "学校  稼働 0",
                "人口と経済",
                "住民: 1 人",
                "世帯: 1 世帯",
                "住宅の空き: 1 戸",
                "雇用: 0 人分",
                "資金: 900",
            ),
            text.lines(),
        )
    }

    /*
    {
      "責務": { "countsHouseholdForOperatingHouseResident": "稼働中の住宅に住民が入居すると、統計の世帯数が1以上になることを確かめる（試験のみ）" },
      "処理": ["住宅と勤務先（稼働中）を作り、住民を入居させる（入居の処理を通す）", "統計の世帯数が1以上で、世帯の行が 1 世帯になることを確かめる"],
      "副作用": "なし",
      "エラー": {},
      "補足": ["世帯が0のままだと、住宅に住民がいても「世帯: 0 世帯」になる不具合を防ぐ"]
    }
    */
    @Test
    fun countsHouseholdForOperatingHouseResident() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        layout.placePlot(PlotId(2L), PlotRect(CellPos(7, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        zoning.setZone(PlotId(2L), ZoneUse.OFFICE)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 10L, 2)
        lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.OFFICE, 0L, 10L, 0)
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        val households = HouseholdRegistry()
        val employment = com.tomiya.citybuilder.process.EmploymentRegistry(lifecycle, jobsPerBuilding = 1)
        val demand = com.tomiya.citybuilder.process.DemandReport(lifecycle, jobsPerBuilding = 1)
        // 入居の処理を通して、世帯が登録されることを確かめる
        com.tomiya.citybuilder.process.PopulationGrowth(lifecycle, employment, households).admit(listOf(CitizenId(7L)), demand)
        val text = CityStatisticsView(lifecycle, households, demand, com.tomiya.citybuilder.process.Treasury(0L)).render()
        assertTrue(households.exportHouseholds().size >= 1)
        assertTrue(text.lines().contains("世帯: 1 世帯"))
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

    /*
    {
      "責務": { "emptyCityShowsZeroRows": "建物が無い都市では、用途ごとの稼働 0 と合計の 0 を全行出すことを確かめる（試験のみ）" },
      "処理": ["建物の無い都市で統計を描く", "用途の行と合計の行がすべて 0 で並ぶことを確かめる"],
      "副作用": "なし",
      "エラー": {},
      "補足": ["0 の用途でも稼働の行は省かない（省くのは 0 の付随項目だけ）"]
    }
    */
    @Test
    fun emptyCityShowsZeroRows() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        val lifecycle = BuildingLifecycle(EventQueue(), layout, ZoningMap(), SimulationClock(), 1_000L)
        val demand = com.tomiya.citybuilder.process.DemandReport(lifecycle, jobsPerBuilding = 5)
        val text = CityStatisticsView(lifecycle, HouseholdRegistry(), demand, com.tomiya.citybuilder.process.Treasury(0L)).render()
        assertEquals(
            listOf(
                "建物",
                "住宅  稼働 0",
                "商業  稼働 0",
                "工業  稼働 0",
                "オフィス  稼働 0",
                "学校  稼働 0",
                "人口と経済",
                "住民: 0 人",
                "世帯: 0 世帯",
                "住宅の空き: 0 戸",
                "雇用: 0 人分",
                "資金: 0",
            ),
            text.lines(),
        )
    }

    /*
    {
      "責務": { "showsNonZeroExtrasOnly": "建設中の建物があるとき、0 の付随項目を省き、0 でない項目だけを二つ目以降に並べることを確かめる（試験のみ）" },
      "処理": ["建設中の建物を一件作り、イベントを処理せずに統計を描く", "住宅の行に建設の件数だけが付くことを確かめる"],
      "副作用": "なし",
      "エラー": {},
      "補足": ["撤去・空室・放棄は 0 のため、行に現れないことも同時に確かめる"]
    }
    */
    @Test
    fun showsNonZeroExtrasOnly() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.RESIDENTIAL)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        // イベントを処理しないので、建物は建設中のまま残る
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, 0L, 100L, 2)
        val demand = com.tomiya.citybuilder.process.DemandReport(lifecycle, jobsPerBuilding = 5)
        val lines = CityStatisticsView(lifecycle, HouseholdRegistry(), demand, com.tomiya.citybuilder.process.Treasury(0L)).render().lines()
        assertEquals("住宅  稼働 0  建設 1", lines[1])
        assertEquals("商業  稼働 0", lines[2])
    }

    /*
    {
      "責務": { "keepsAllLinesWithinLimitWithoutOmission": "住宅と商業の需要を渡した時、上限行数（20 行）以内の行はすべて出て、省略の行が無いことを確かめる（試験のみ）" },
      "処理": ["住宅と商業の需要を両方渡して、全行数（18 行）を数える", "全行が出て、最後の行が「…ほか N 行」にならないことを確かめる"],
      "副作用": "なし",
      "エラー": {},
      "補足": ["上限行数（20 行）を超えない入力のため、省略は起きない", "雇用の行は勤務先の登録を渡した時だけ出るため、この試験には含めない"]
    }
    */
    @Test
    fun keepsAllLinesWithinLimitWithoutOmission() {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        val lifecycle = BuildingLifecycle(EventQueue(), layout, ZoningMap(), SimulationClock(), 1_000L)
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        val demand = com.tomiya.citybuilder.process.DemandReport(lifecycle, jobsPerBuilding = 5)
        val model = ResidentialDemand(inflow = com.tomiya.citybuilder.process.InflowTarget(baseArrivals = 3L, jobsPullPercent = 0, satisfactionPercent = 100, taxBurdenPercent = 0), scale = 1L, attractivenessPercent = 100, affordabilityPercent = 100)
        val commercial = CommercialDemand(lifecycle, InventoryLedger(), storeSlotUnits = 2L, perResidentPurchase = 0L, scale = 10L, attractivenessPercent = 100, affordabilityPercent = 100)
        val lines = CityStatisticsView(lifecycle, HouseholdRegistry(), demand, com.tomiya.citybuilder.process.Treasury(500L), model, commercial).render().lines()
        assertEquals(18, lines.size)
        assertTrue(lines.size <= CityStatisticsView.MAX_LINES)
        assertEquals("建物", lines.first())
        assertFalse(lines.any { it.startsWith("…ほか ") })
    }

    /*
    {
      "責務": { "omitsOverflowLinesWithCount": "上限行数を超える行の一覧を渡した時、上限行数ちょうどに収まり、最後の行が省いた数の「…ほか 4 行」になることを確かめる（試験のみ）" },
      "処理": ["上限行数より三行多い行の一覧を作る", "limitLines に渡し、結果の行数が上限行数（20 行）であることを確かめる", "最後の行が「…ほか 4 行」であることを確かめる"],
      "副作用": "なし",
      "エラー": {},
      "補足": ["省いた数は、渡した行数 23 から残した行数 19 を引いた 4 行（上限より三行多い分 + 最後の省略の一行）"]
    }
    */
    @Test
    fun omitsOverflowLinesWithCount() {
        val lifecycle = BuildingLifecycle(EventQueue(), CityLayout(TerrainGrid(20, 20, emptySet())), ZoningMap(), SimulationClock(), 1_000L)
        val demand = com.tomiya.citybuilder.process.DemandReport(lifecycle, jobsPerBuilding = 5)
        val view = CityStatisticsView(lifecycle, HouseholdRegistry(), demand, com.tomiya.citybuilder.process.Treasury(0L))
        val input = (1..CityStatisticsView.MAX_LINES + 3).map { "行$it" }
        val limited = view.limitLines(input)
        assertEquals(CityStatisticsView.MAX_LINES, limited.size)
        assertEquals("…ほか 4 行", limited.last())
    }

    /*
    {
      "責務": { "omitsDemandLinesWhenNotGiven": "需要の計算を渡さない時、住宅と商業の需要の行を出さないことを確かめる（試験のみ）" },
      "処理": ["需要の計算を渡さずに統計を描く", "最後の行が資金の行であり、需要の行が無いことを確かめる"],
      "副作用": "なし",
      "エラー": {},
      "補足": ["需要の行は任意の表示で、無い時は行数を増やさない"]
    }
    */
    @Test
    fun omitsDemandLinesWhenNotGiven() {
        val lifecycle = BuildingLifecycle(EventQueue(), CityLayout(TerrainGrid(20, 20, emptySet())), ZoningMap(), SimulationClock(), 1_000L)
        val demand = com.tomiya.citybuilder.process.DemandReport(lifecycle, jobsPerBuilding = 5)
        val lines = CityStatisticsView(lifecycle, HouseholdRegistry(), demand, com.tomiya.citybuilder.process.Treasury(500L)).render().lines()
        assertEquals("資金: 500", lines.last())
        assertEquals(0, lines.count { it.startsWith("住宅の需要") || it.startsWith("商業の需要") })
    }
}
