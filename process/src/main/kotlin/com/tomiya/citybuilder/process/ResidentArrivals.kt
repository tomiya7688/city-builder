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
    private val perThousandPeriods: Int,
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
        val count = arrivalsIn(period)
        if (count == 0) return 0
        val arrivals = (0 until count).map { CitizenId(ARRIVAL_BASE + period * MAX_PER_PERIOD + it) }
        return growth.admit(arrivals, DemandReport(lifecycle, jobsPerBuilding))
    }

    /*
    {
      "責務": { "arrivalsIn": "その期に来る人数を返す。1人未満の端数は次の期へ繰り越す" },
      "処理": ["期の終わりまでの累計から、期の始まりまでの累計を引く（期の番号だけで決まり、保存は要らない）"],
      "引数": { "period": "期の番号（0 から）" },
      "戻り値": { "count": "来る人数" }
    }
    */
    private fun arrivalsIn(period: Long): Int {
        // 累計の式は 1000 期で一巡するので、余りで計算して桁あふれを避ける
        val phase = period % 1_000L
        return ((phase + 1L) * perThousandPeriods / 1_000L - phase * perThousandPeriods / 1_000L).toInt()
    }

    companion object {
        // 一期間に来る住民の数の上限（ID の割り振りの幅）
        const val MAX_PER_PERIOD = 1_000

        // 来る住民の ID の始まり（既存の住民の ID と離す）
        const val ARRIVAL_BASE = 1_000_000_000L
    }
}
