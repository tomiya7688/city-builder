package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.BuildingState
import com.tomiya.citybuilder.process.BuildingLifecycle
import com.tomiya.citybuilder.process.DemandReport
import com.tomiya.citybuilder.process.HouseholdRegistry
import com.tomiya.citybuilder.process.Treasury
import com.tomiya.citybuilder.process.ZoneUse

/*
{
  "責務": { "CityStatisticsView": "建物・住民・世帯の件数を、用途と状態ごとに表示用の文字にまとめる（読み取りのみ）" },
  "フィールド": {
    "lifecycle": "建物の状態（参照のみ）",
    "households": "世帯の構成（参照のみ）"
  },
  "処理": ["用途ごとに稼働中・建設中・撤去中の建物数を数える", "住民の総数と世帯数を数える", "行ごとに整えて返す"],
  "副作用": {},
  "補足": ["統計は表示のための計算であり、都市の状態を変えない", "数はProcessの状態から毎回数える"]
}
*/
final class CityStatisticsView(
    private val lifecycle: BuildingLifecycle,
    private val households: HouseholdRegistry,
    private val demand: DemandReport,
    private val treasury: Treasury,
) {

    /*
    {
      "責務": { "render": "統計を行の文字列にする" },
      "処理": ["用途ごとの建物数を状態別に数える", "住民数と世帯数を加える"],
      "戻り値": { "text": "改行で区切った統計の文字列" }
    }
    */
    fun render(): String {
        val buildings = lifecycle.exportBuildings()
        val lines = ZoneUse.entries.map { use ->
            val mine = buildings.filter { it.use == use }
            val operating = mine.count { it.state == BuildingState.OPERATING }
            val constructing = mine.count { it.state == BuildingState.UNDER_CONSTRUCTION }
            val demolishing = mine.count { it.state == BuildingState.DEMOLISHING }
            val vacant = mine.count { it.state == BuildingState.VACANT }
            val abandoned = mine.count { it.state == BuildingState.ABANDONED }
            "${useLabel(use)}: 稼働 $operating / 建設中 $constructing / 撤去中 $demolishing / 空室 $vacant / 放棄 $abandoned"
        }
        val residents = buildings.sumOf { it.residents.size }
        return (lines + listOf(
            "住民: $residents 人",
            "世帯: ${households.exportHouseholds().size} 世帯",
            "住宅の空き: ${demand.housingVacancy()} 戸",
            "雇用: ${demand.jobs()} 人分",
            "資金: ${treasury.balance()}",
        )).joinToString("\n")
    }

    // 用途の表示名
    private fun useLabel(use: ZoneUse): String = when (use) {
        ZoneUse.RESIDENTIAL -> "住宅"
        ZoneUse.COMMERCIAL -> "商業"
        ZoneUse.INDUSTRIAL -> "工業"
        ZoneUse.OFFICE -> "オフィス"
    }
}
