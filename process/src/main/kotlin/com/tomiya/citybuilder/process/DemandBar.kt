package com.tomiya.citybuilder.process

/*
{
  "責務": { "DemandBar": "用途の不足を、0〜100の需要バーへ変換する（POPULATION_ECONOMY §3 の初期形）" },
  "フィールド": {},
  "処理": [
    "不足を基準の規模で正規化して0〜100にする",
    "魅力と手頃さ（百分率）を掛け、0〜100に収める"
  ],
  "副作用": {},
  "エラー": { "IllegalArgumentException": "基準の規模が1未満、または魅力・手頃さが0未満" },
  "補足": [
    "用途ごとの不足の定義は人口・商業などのモデルの後続で決める（ここでは受け取るだけ）",
    "係数はGAME_BALANCE_RELEASEのデータから渡す（既定値を持たない）",
    "整数の計算で行い、誤差を出さない"
  ]
}
*/
final class DemandBar {

    /*
    {
      "責務": { "bar": "不足を需要バー（0〜100）へ変換する" },
      "処理": [
        "不足が0以下なら需要は0",
        "基準の規模で正規化し、100を上限にする",
        "魅力と手頃さの百分率を掛け、100で割って戻す",
        "0〜100に収める"
      ],
      "引数": {
        "shortage": "不足（需要の元になる数）",
        "scale": "基準の規模（不足がこの値の時に正規化で100になる）",
        "attractivenessPercent": "都市の魅力（百分率、100で影響なし）",
        "affordabilityPercent": "手頃さ（百分率、100で影響なし）"
      },
      "戻り値": { "bar": "需要バー（0〜100の整数）" },
      "エラー": { "IllegalArgumentException": "基準の規模が1未満、または魅力・手頃さが0未満" }
    }
    */
    fun bar(shortage: Long, scale: Long, attractivenessPercent: Int, affordabilityPercent: Int): Int {
        require(scale >= 1) { "基準の規模は 1 以上である必要があります: $scale" }
        require(attractivenessPercent >= 0 && affordabilityPercent >= 0) { "魅力と手頃さは 0 以上である必要があります" }
        // 不足が無ければ需要は無い
        if (shortage <= 0L) return 0
        val normalized = minOf(100L, shortage * 100L / scale)
        val bar = normalized * attractivenessPercent / 100L * affordabilityPercent / 100L
        return bar.coerceIn(0L, 100L).toInt()
    }
}
