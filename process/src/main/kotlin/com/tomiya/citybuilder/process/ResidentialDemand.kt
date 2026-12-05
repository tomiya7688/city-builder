package com.tomiya.citybuilder.process

/*
{
  "責務": { "ResidentialDemand": "住宅の需要バーを、流入希望（InflowTarget）と住宅の空きから求める（POPULATION_ECONOMY §3 の住宅の行）" },
  "フィールド": {
    "inflow": "流入希望を求める式（雇用の数と基礎の人数から求める）",
    "scale": "基準の規模（バランスデータ）",
    "attractivenessPercent": "都市の魅力（百分率）",
    "affordabilityPercent": "手頃さ（百分率）"
  },
  "処理": ["住宅の不足を、流入希望から住宅の空きを引いて求める", "DemandBarで需要バーにする"],
  "副作用": {},
  "エラー": { "IllegalArgumentException": "基準・係数が不正（流入希望の検査は InflowTarget が行う）" },
  "補足": ["流入希望は InflowTarget が雇用の数から求める（満足度・税負担は人口のモデルの後続）", "不足が負なら需要は0（空き住戸が多い）"]
}
*/
final class ResidentialDemand(
    private val inflow: InflowTarget,
    private val scale: Long,
    private val attractivenessPercent: Int,
    private val affordabilityPercent: Int,
) {

    /*
    {
      "責務": { "bar": "住宅の需要バー（0〜100）を返す" },
      "処理": ["住宅の不足を求める", "DemandBarで需要バーにする"],
      "引数": { "demand": "稼働中の建物から求めた需要の指標" },
      "戻り値": { "bar": "需要バー（0〜100）" }
    }
    */
    fun bar(demand: DemandReport): Int =
        DemandBar().bar(shortage(demand), scale, attractivenessPercent, affordabilityPercent)

    /*
    {
      "責務": { "shortage": "住宅の不足（流入希望から住宅の空きを引いた数）を返す" },
      "処理": ["流入希望から住宅の空きを引く"],
      "引数": { "demand": "需要の指標" },
      "戻り値": { "shortage": "不足（負なら空き住戸が多い）" }
    }
    */
    fun shortage(demand: DemandReport): Long = inflow.desiredArrivals(demand) - demand.housingVacancy()

    /*
    {
      "責務": { "reason": "住宅の需要の理由を、表示用の文字で返す（設計書 §3 の内訳の理由）" },
      "処理": ["不足が正なら住宅が不足していると返す", "そうでなければ空き住戸が多いと返す"],
      "引数": { "demand": "需要の指標" },
      "戻り値": { "reason": "理由の文字" }
    }
    */
    fun reason(demand: DemandReport): String =
        if (shortage(demand) > 0L) "住宅が不足しています" else "空き住戸が多いです"
}
