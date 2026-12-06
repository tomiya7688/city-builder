package com.tomiya.citybuilder.process

/*
{
  "責務": { "InflowTarget": "一期間に都市へ来たい人数（流入希望）を、基礎の人数・雇用の数・満足度・税負担から求める（POPULATION_ECONOMY §6 の転入の初期形）" },
  "フィールド": {
    "baseArrivals": "雇用に関係なく来る基礎の人数（バランスデータ）",
    "jobsPullPercent": "雇用の数一つあたりに来たい人数の百分率（バランスデータ）",
    "satisfactionPercent": "都市の満足度（百分率、100で影響なし）",
    "taxBurdenPercent": "税の負担（百分率、0で影響なし。100で流入は0）"
  },
  "処理": [
    "雇用の数に百分率を掛けて100で割り、基礎の人数と足す",
    "満足度の百分率を掛けて100で割る",
    "税の負担を引いた百分率を掛けて100で割り、0以上に収める"
  ],
  "副作用": {},
  "エラー": { "IllegalArgumentException": "基礎の人数が負、百分率が負、または税の負担が100を超える" },
  "補足": [
    "手頃さ・域外接続・公共サービスは人口のモデルの後続で加える",
    "係数はGAME_BALANCE_RELEASEのデータから渡す（既定値を持たない）",
    "整数の計算で行い、誤差を出さない"
  ]
}
*/
final class InflowTarget(
    private val baseArrivals: Long,
    private val jobsPullPercent: Int,
    private val satisfactionPercent: Int,
    private val taxBurdenPercent: Int,
) {

    init {
        // 基礎の人数と百分率は負にならない
        require(baseArrivals >= 0L) { "基礎の人数は 0 以上である必要があります: $baseArrivals" }
        require(jobsPullPercent >= 0) { "雇用の百分率は 0 以上である必要があります: $jobsPullPercent" }
        require(satisfactionPercent >= 0) { "満足度の百分率は 0 以上である必要があります: $satisfactionPercent" }
        require(taxBurdenPercent in 0..100) { "税の負担は 0〜100 の百分率である必要があります: $taxBurdenPercent" }
    }

    /*
    {
      "責務": { "desiredArrivals": "一期間の流入希望の人数を返す" },
      "処理": ["雇用の数から百分率分を求め、基礎の人数と足す", "満足度と税の負担を掛ける"],
      "引数": { "demand": "雇用の数を持つ需要の指標" },
      "戻り値": { "arrivals": "流入希望の人数（0以上）" }
    }
    */
    fun desiredArrivals(demand: DemandReport): Long {
        val pulled = demand.jobs().toLong() * jobsPullPercent / 100L
        val raw = baseArrivals + pulled
        // 満足度を掛け、税の負担の分を引いて割り戻す
        val satisfied = raw * satisfactionPercent / 100L
        return satisfied * (100L - taxBurdenPercent) / 100L
    }
}
