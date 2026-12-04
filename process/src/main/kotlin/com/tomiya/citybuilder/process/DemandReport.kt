package com.tomiya.citybuilder.process

/*
{
  "責務": { "DemandReport": "稼働中の建物から、住宅の空きと雇用の数を求める（都市の需要の最小の指標）" },
  "フィールド": {
    "lifecycle": "建物の状態（参照のみ）",
    "jobsPerBuilding": "稼働中の一棟あたりの雇用数（バランスデータから渡す）"
  },
  "処理": [
    "稼働中の住宅の定員と住民の数から空きを求める",
    "稼働中の商業・工業・オフィスの棟数に雇用数を掛けて雇用を求める"
  ],
  "副作用": {},
  "エラー": { "IllegalArgumentException": "雇用数が負" },
  "補足": ["数値の既定値は持たない（GAME_BALANCE_RELEASE のデータから渡す）", "需要の計算式そのもの（人口と雇用の釣り合い）は後続"]
}
*/
final class DemandReport(
    private val lifecycle: BuildingLifecycle,
    private val jobsPerBuilding: Int,
) {
    init {
        // 雇用数は負にならない
        require(jobsPerBuilding >= 0) { "雇用数は 0 以上である必要があります: $jobsPerBuilding" }
    }

    /*
    {
      "責務": { "housingVacancy": "稼働中の住宅の空き（定員から住民を引いた数）を返す" },
      "処理": ["稼働中の住宅の定員の合計から住民の合計を引く"],
      "戻り値": { "vacancy": "住宅の空き" }
    }
    */
    fun housingVacancy(): Int = lifecycle.exportBuildings()
        .filter { (it.state == BuildingState.OPERATING || it.state == BuildingState.VACANT) && it.use == ZoneUse.RESIDENTIAL }
        .sumOf { it.capacity - it.residents.size }

    /*
    {
      "責務": { "jobs": "稼働中の非住宅の建物が生む雇用の数を返す" },
      "処理": ["稼働中の商業・工業・オフィスの棟数に、一棟あたりの雇用数を掛ける"],
      "戻り値": { "jobs": "雇用の数" }
    }
    */
    fun jobs(): Int = lifecycle.exportBuildings()
        .count { it.state == BuildingState.OPERATING && it.use != ZoneUse.RESIDENTIAL } * jobsPerBuilding
}
