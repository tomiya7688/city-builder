package com.tomiya.citybuilder.process

/*
{
  "責務": { "IndustrialDemand": "商品ごとの工業の不足（工業の生産需要 − 既存の有効な生産の供給）を求める（POPULATION_ECONOMY §4 の工業の不足）" },
  "フィールド": {
    "lifecycle": "建物の状態（参照のみ。営業中の工業と、需要を生む建物を数える）",
    "ledger": "在庫の台帳（参照のみ）",
    "productionSlotUnits": "工場一棟が生産できる数量の上限（バランスデータ）",
    "perBuildingNeed": "需要を生む建物一棟が必要とする数量（バランスデータ）",
    "scale": "需要バーの基準の規模（バランスデータ）",
    "attractivenessPercent": "都市の魅力（百分率）",
    "affordabilityPercent": "手頃さ（百分率）"
  },
  "処理": [
    "需要を生む建物（稼働中の住宅と商業）の数に一棟あたりの必要量を掛け、生産の需要とする",
    "営業中の工業ごとに、在庫と生産の枠の小さい方を足し、既存の有効な供給とする",
    "生産の需要から供給を引く"
  ],
  "副作用": {},
  "エラー": { "IllegalArgumentException": "生産の枠・必要量・基準の規模が不正" },
  "補足": ["工業の原料は在庫の台帳の同じ商品を使う（素材の連鎖は後続）", "不足は負になりうる"]
}
*/
final class IndustrialDemand(
    private val lifecycle: BuildingLifecycle,
    private val ledger: InventoryLedger,
    private val productionSlotUnits: Long,
    private val perBuildingNeed: Long,
    private val scale: Long,
    private val attractivenessPercent: Int,
    private val affordabilityPercent: Int,
) {
    init {
        // 生産の枠と必要量は負にならず、基準の規模は1以上
        require(productionSlotUnits >= 0L) { "生産の枠は 0 以上である必要があります: $productionSlotUnits" }
        require(perBuildingNeed >= 0L) { "一棟あたりの必要量は 0 以上である必要があります: $perBuildingNeed" }
        require(scale >= 1L) { "基準の規模は 1 以上である必要があります: $scale" }
    }

    /*
    {
      "責務": { "shortage": "商品の工業の不足を返す" },
      "処理": ["生産の需要を求める", "既存の有効な供給を求める", "需要から供給を引く"],
      "引数": { "good": "商品" },
      "戻り値": { "shortage": "不足（負なら供給が多い）" }
    }
    */
    fun shortage(good: GoodCategory): Long = demand() - supply(good)

    /*
    {
      "責務": { "bar": "商品の工業の需要バー（0〜100）を返す（DemandBar で正規化する）" },
      "処理": ["不足を求める", "DemandBar で需要バーにする"],
      "引数": { "good": "商品" },
      "戻り値": { "bar": "需要バー（0〜100）" }
    }
    */
    fun bar(good: GoodCategory): Int =
        DemandBar().bar(shortage(good), scale, attractivenessPercent, affordabilityPercent)

    /*
    {
      "責務": { "reason": "商品の工業の需要の理由を、表示用の文字で返す" },
      "処理": ["不足が正なら工場が不足していると返す", "そうでなければ工場が足りていると返す"],
      "引数": { "good": "商品" },
      "戻り値": { "reason": "理由の文字" }
    }
    */
    fun reason(good: GoodCategory): String =
        if (shortage(good) > 0L) "工場が不足しています" else "工場が足りています"

    /*
    {
      "責務": { "demand": "生産の需要の合計を返す" },
      "処理": ["需要を生む建物の数に一棟あたりの必要量を掛ける"],
      "戻り値": { "demand": "生産の需要" }
    }
    */
    private fun demand(): Long =
        lifecycle.exportBuildings()
            .count { it.state == BuildingState.OPERATING && (it.use == ZoneUse.RESIDENTIAL || it.use == ZoneUse.COMMERCIAL) }
            .toLong() * perBuildingNeed

    /*
    {
      "責務": { "supply": "営業中の工業が商品を生産できる量の合計を返す" },
      "処理": ["営業中の工業ごとに、在庫と生産の枠の小さい方を足す"],
      "引数": { "good": "商品" },
      "戻り値": { "supply": "有効な供給" }
    }
    */
    private fun supply(good: GoodCategory): Long =
        lifecycle.exportBuildings()
            .filter { it.use == ZoneUse.INDUSTRIAL && it.state == BuildingState.OPERATING }
            .sumOf { minOf(productionSlotUnits, ledger.stockAt(it.id, good)) }
}
