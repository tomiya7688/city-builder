package com.tomiya.citybuilder.process

/*
{
  "責務": { "ResidentArrivals": "締めた財政の期間ごとに、来る住民を受け入れる（住宅と雇用の空きの範囲で PopulationGrowth が決める）" },
  "フィールド": {
    "growth": "住民の受け入れ（入居と勤務先の割り当て）",
    "lifecycle": "建物の状態（需要の集計に使う）",
    "jobsPerBuilding": "非住宅の建物一棟あたりの雇用の数",
    "perPeriod": "一期間に来る住民の数"
  },
  "処理": [
    "期間の番号と一期間の人数から、来る住民の ID を決める",
    "現在の状態から需要を作り、来る住民を一度受け入れる"
  ],
  "副作用": { "buildings": "住民が入居する", "employment": "勤務先が決まる" },
  "補足": [
    "ID は期間の番号から決まるので、保存しなくても再開時に重複しない",
    "来なかった人（空きが無い時）は、その期間で消える"
  ]
}
*/
final class ResidentArrivals(
    private val growth: PopulationGrowth,
    private val lifecycle: BuildingLifecycle,
    private val jobsPerBuilding: Int,
    private val perPeriod: Int,
) {
    /*
    {
      "責務": { "admitForPeriod": "一期間に来る住民を受け入れ、受け入れた人数を返す" },
      "処理": ["来る人数が 0 なら何もしない", "期間の番号から ID を作り、需要を作って受け入れる"],
      "引数": { "period": "締めた財政の期間の番号（0 から）" },
      "戻り値": { "admitted": "受け入れた人数" },
      "副作用": { "buildings": "住民が入居する", "employment": "勤務先が決まる" }
    }
    */
    fun admitForPeriod(period: Long): Int {
        if (perPeriod == 0) return 0
        val arrivals = (0 until perPeriod).map { CitizenId(ARRIVAL_BASE + period * MAX_PER_PERIOD + it) }
        return growth.admit(arrivals, DemandReport(lifecycle, jobsPerBuilding))
    }

    companion object {
        // 一期間に来る住民の数の上限（ID の割り振りの幅）
        const val MAX_PER_PERIOD = 1_000

        // 来る住民の ID の始まり（既存の住民の ID と離す）
        const val ARRIVAL_BASE = 1_000_000_000L
    }
}
