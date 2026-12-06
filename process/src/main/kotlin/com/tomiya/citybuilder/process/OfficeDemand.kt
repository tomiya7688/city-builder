package com.tomiya.citybuilder.process

/*
{
  "責務": { "OfficeDemand": "オフィスの就業需要（教育を受けた住民の数）と、営業中のオフィスの就業枠との不足を求める（POPULATION_ECONOMY §3 のオフィスの行）" },
  "フィールド": {
    "lifecycle": "建物の状態（参照のみ。住民と営業中のオフィスを数える）",
    "educatedPercent": "住民のうち教育を受けた人の割合（百分率。教育のモデルができるまでのバランスデータ）",
    "jobsPerOffice": "オフィス一棟の就業枠（バランスデータ）",
    "scale": "需要バーの基準の規模（バランスデータ）",
    "attractivenessPercent": "都市の魅力（百分率）",
    "affordabilityPercent": "手頃さ（百分率）"
  },
  "処理": [
    "住民数に教育を受けた割合を掛けて、就業の需要とする",
    "営業中のオフィスの数に一棟の就業枠を掛けて、供給とする",
    "需要から供給を引き、DemandBarで需要バーにする"
  ],
  "副作用": {},
  "エラー": { "IllegalArgumentException": "割合が0〜100の外、または就業枠・基準の規模が不正" },
  "補足": [
    "教育の水準は住民ごとには持たないため、割合で近似する（後続で教育のモデルに置き換える）",
    "不足は負になりうる（就業枠が多い）。理由は「就業の人材が不足しています」か「就業枠が足りています」"
  ]
}
*/
final class OfficeDemand(
    private val lifecycle: BuildingLifecycle,
    private val educatedPercent: Int,
    private val jobsPerOffice: Long,
    private val scale: Long,
    private val attractivenessPercent: Int,
    private val affordabilityPercent: Int,
) {
    init {
        // 割合は 0〜100 の百分率、就業枠と基準の規模は正しい範囲
        require(educatedPercent in 0..100) { "教育を受けた割合は 0〜100 の百分率である必要があります: $educatedPercent" }
        require(jobsPerOffice >= 0L) { "一棟の就業枠は 0 以上である必要があります: $jobsPerOffice" }
        require(scale >= 1L) { "基準の規模は 1 以上である必要があります: $scale" }
    }

    /*
    {
      "責務": { "shortage": "オフィスの就業の不足（需要 − 供給）を返す" },
      "処理": ["教育を受けた住民の数を求める", "営業中のオフィスの就業枠を足す", "需要から供給を引く"],
      "戻り値": { "shortage": "不足（負なら就業枠が多い）" }
    }
    */
    fun shortage(): Long = educatedResidents() - officeJobs()

    /*
    {
      "責務": { "bar": "オフィスの需要バー（0〜100）を返す" },
      "処理": ["不足を求める", "DemandBarで需要バーにする"],
      "戻り値": { "bar": "需要バー（0〜100）" }
    }
    */
    fun bar(): Int = DemandBar().bar(shortage(), scale, attractivenessPercent, affordabilityPercent)

    /*
    {
      "責務": { "reason": "オフィスの需要の理由を、表示用の文字で返す" },
      "処理": ["不足が正なら人材が不足していると返す", "そうでなければ就業枠が足りていると返す"],
      "戻り値": { "reason": "理由の文字" }
    }
    */
    fun reason(): String =
        if (shortage() > 0L) "就業の人材が不足しています" else "就業枠が足りています"

    /*
    {
      "責務": { "educatedResidents": "教育を受けた住民の数（割合による近似）を返す" },
      "処理": ["全建物の住民を数え、割合を掛けて100で割る"],
      "戻り値": { "count": "教育を受けた住民の数" }
    }
    */
    private fun educatedResidents(): Long =
        lifecycle.exportBuildings().sumOf { it.residents.size.toLong() } * educatedPercent / 100L

    /*
    {
      "責務": { "officeJobs": "営業中のオフィスの就業枠の合計を返す" },
      "処理": ["営業中のオフィスの数に一棟の就業枠を掛ける"],
      "戻り値": { "jobs": "就業枠の合計" }
    }
    */
    private fun officeJobs(): Long =
        lifecycle.exportBuildings()
            .count { it.use == ZoneUse.OFFICE && it.state == BuildingState.OPERATING }
            .toLong() * jobsPerOffice
}
