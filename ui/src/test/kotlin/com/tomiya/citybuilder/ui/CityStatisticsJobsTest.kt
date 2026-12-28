package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.BuildingId
import com.tomiya.citybuilder.process.BuildingLifecycle
import com.tomiya.citybuilder.process.CellPos
import com.tomiya.citybuilder.process.CitizenId
import com.tomiya.citybuilder.process.CityLayout
import com.tomiya.citybuilder.process.DemandReport
import com.tomiya.citybuilder.process.EmploymentRegistry
import com.tomiya.citybuilder.process.EventQueue
import com.tomiya.citybuilder.process.HouseholdRegistry
import com.tomiya.citybuilder.process.PlotId
import com.tomiya.citybuilder.process.PlotRect
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.process.TerrainGrid
import com.tomiya.citybuilder.process.Treasury
import com.tomiya.citybuilder.process.ZoneUse
import com.tomiya.citybuilder.process.ZoningMap
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 統計の雇用の行（就業数・雇用の空き）が、既存の勤務先の登録の値を表示することを確認する
final class CityStatisticsJobsTest {

    /*
    {
      "責務": { "buildOfficeWithOneWorker": "稼働中の事務所を一棟作り、住民を一人勤務させる（試験の準備のみ）" },
      "処理": ["事務所の区画を置き、建設を終えるまで事象を進める", "雇用数3の勤務先の登録に住民を一人割り当てる"],
      "戻り値": { "lifecycle": "建物の状態", "employment": "勤務先の登録（雇用数3）", "demand": "需要の指標（雇用数3）" },
      "副作用": "試験用の建物と勤務先を作る",
      "エラー": {},
      "補足": ["就業数は1人、雇用の空きは 3 - 1 = 2 人分になる"]
    }
    */
    private fun buildOfficeWithOneWorker(): Triple<BuildingLifecycle, EmploymentRegistry, DemandReport> {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(2L), PlotRect(CellPos(7, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(2L), ZoneUse.OFFICE)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.OFFICE, 0L, 10L, 0)
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        val employment = EmploymentRegistry(lifecycle, jobsPerBuilding = 3)
        employment.assign(CitizenId(7L), BuildingId(2L))
        val demand = DemandReport(lifecycle, jobsPerBuilding = 3)
        return Triple(lifecycle, employment, demand)
    }

    /*
    {
      "責務": { "showsEmploymentAndVacantJobs": "勤務先の登録を渡すと、就業数と雇用の空きの行が統計に出ることを確かめる（試験のみ）" },
      "処理": ["事務所に住民を一人勤務させ、勤務先の登録を渡して統計を描く", "就業数の行が 1 人、雇用の空きの行が 2 人分であることを確かめる"],
      "副作用": "なし",
      "エラー": {},
      "補足": ["行の文字列は CityStatisticsView の整形の結果をそのまま見る"]
    }
    */
    @Test
    fun showsEmploymentAndVacantJobsWhenRegistryIsGiven() {
        val (lifecycle, employment, demand) = buildOfficeWithOneWorker()
        val text = CityStatisticsView(
            lifecycle,
            HouseholdRegistry(),
            demand,
            Treasury(0L),
            employment = employment,
        ).render()
        val lines = text.lines()
        assertTrue(lines.contains("就業数: 1 人"), "就業数の行が無い: $lines")
        assertTrue(lines.contains("雇用の空き: 2 人分"), "雇用の空きの行が無い: $lines")
    }

    /*
    {
      "責務": { "omitsEmploymentRowsWithoutRegistry": "勤務先の登録を渡さない時は、就業数と雇用の空きの行を出さないことを確かめる（試験のみ）" },
      "処理": ["勤務先の登録を渡さずに統計を描く", "就業数と雇用の空きの行が無いことを確かめる"],
      "副作用": "なし",
      "エラー": {},
      "補足": ["既存の呼び出し（勤務先の登録を渡さない）の表示を変えないための確認"]
    }
    */
    @Test
    fun omitsEmploymentRowsWithoutRegistry() {
        val (lifecycle, _, demand) = buildOfficeWithOneWorker()
        val lines = CityStatisticsView(
            lifecycle,
            HouseholdRegistry(),
            demand,
            Treasury(0L),
        ).render().lines()
        assertFalse(lines.any { it.startsWith("就業数") || it.startsWith("雇用の空き") }, "雇用の行が出ている: $lines")
    }
}
