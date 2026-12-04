package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.Building
import com.tomiya.citybuilder.process.BuildingState
import com.tomiya.citybuilder.process.BuildingLifecycle
import com.tomiya.citybuilder.process.DemandReport
import com.tomiya.citybuilder.process.HouseholdRegistry
import com.tomiya.citybuilder.process.Treasury
import com.tomiya.citybuilder.process.ZoneUse

/*
{
  "責務": { "CityStatisticsView": "建物・住民・世帯・住宅の空き・雇用・資金を、表示用の文字の表にまとめる（読み取りのみ）" },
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
      "責務": { "render": "統計を行の文字列にする（集計は他の関数に任せ、ここは整形だけ）" },
      "処理": ["用途ごとの行を整形する", "住民・世帯・住宅の空き・雇用・資金の行を加える"],
      "戻り値": { "text": "改行で区切った統計の文字列" }
    }
    */
    fun render(): String {
        val buildings = lifecycle.exportBuildings()
        val useLines = ZoneUse.entries.map { useLine(it, buildings) }
        return (useLines + totalLines(buildings)).joinToString("\n")
    }

    /*
    {
      "責務": { "useLine": "一つの用途の状態ごとの件数を、一行の文字列にする" },
      "処理": ["その用途の建物を状態ごとに数える", "行の文字列に整える"],
      "引数": { "use": "用途", "buildings": "建物の一覧" },
      "戻り値": { "line": "一行の文字列" }
    }
    */
    private fun useLine(use: ZoneUse, buildings: List<Building>): String {
        val mine = buildings.filter { it.use == use }
        fun count(state: BuildingState): Int = mine.count { it.state == state }
        return "${useLabel(use)}: 稼働 ${count(BuildingState.OPERATING)} / 建設中 ${count(BuildingState.UNDER_CONSTRUCTION)} / " +
            "撤去中 ${count(BuildingState.DEMOLISHING)} / 空室 ${count(BuildingState.VACANT)} / 放棄 ${count(BuildingState.ABANDONED)}"
    }

    /*
    {
      "責務": { "totalLines": "住民・世帯・住宅の空き・雇用・資金の行を作る" },
      "処理": ["住民数・世帯数・住宅の空き・雇用・資金を数えて行にする"],
      "引数": { "buildings": "建物の一覧" },
      "戻り値": { "lines": "合計の行" }
    }
    */
    private fun totalLines(buildings: List<Building>): List<String> = listOf(
        "住民: ${buildings.sumOf { it.residents.size }} 人",
        "世帯: ${households.exportHouseholds().size} 世帯",
        "住宅の空き: ${demand.housingVacancy()} 戸",
        "雇用: ${demand.jobs()} 人分",
        "資金: ${treasury.balance()}",
    )

    // 用途の表示名
    private fun useLabel(use: ZoneUse): String = when (use) {
        ZoneUse.RESIDENTIAL -> "住宅"
        ZoneUse.COMMERCIAL -> "商業"
        ZoneUse.INDUSTRIAL -> "工業"
        ZoneUse.OFFICE -> "オフィス"
    }
}
