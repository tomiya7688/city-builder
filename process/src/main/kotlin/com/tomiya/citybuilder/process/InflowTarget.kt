package com.tomiya.citybuilder.process

/*
{
  "責務": { "InflowTarget": "一期間に都市へ来たい人数（流入希望）を、基礎の人数と雇用の数から求める（POPULATION_ECONOMY §6 の転入の初期形）" },
  "フィールド": {
    "baseArrivals": "雇用に関係なく来る基礎の人数（バランスデータ）",
    "jobsPullPercent": "雇用の数一つあたりに来たい人数の百分率（バランスデータ）"
  },
  "処理": [
    "雇用の数に百分率を掛けて100で割る",
    "基礎の人数と足し、0以上に収める"
  ],
  "副作用": {},
  "エラー": { "IllegalArgumentException": "基礎の人数が負、または百分率が負" },
  "補足": [
    "満足度・税負担・手頃さは人口のモデルの後続で加える（ここでは受け取らない）",
    "係数はGAME_BALANCE_RELEASEのデータから渡す（既定値を持たない）",
    "整数の計算で行い、誤差を出さない"
  ]
}
*/
final class InflowTarget(
    private val baseArrivals: Long,
    private val jobsPullPercent: Int,
) {

    init {
        // 基礎の人数と百分率は負にならない
        require(baseArrivals >= 0L) { "基礎の人数は 0 以上である必要があります: $baseArrivals" }
        require(jobsPullPercent >= 0) { "雇用の百分率は 0 以上である必要があります: $jobsPullPercent" }
    }

    /*
    {
      "責務": { "desiredArrivals": "一期間の流入希望の人数を返す" },
      "処理": ["雇用の数から百分率分を求め、基礎の人数と足す"],
      "引数": { "demand": "雇用の数を持つ需要の指標" },
      "戻り値": { "arrivals": "流入希望の人数（0以上）" }
    }
    */
    fun desiredArrivals(demand: DemandReport): Long {
        val pulled = demand.jobs().toLong() * jobsPullPercent / 100L
        return baseArrivals + pulled
    }
}
