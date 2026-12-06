package com.tomiya.citybuilder.process

/*
{
  "責務": { "CommercialDemand": "商品ごとの商業の不足（購買需要 − 既存の有効な店舗の供給）を求める（POPULATION_ECONOMY §4 の商業の不足）" },
  "フィールド": {
    "lifecycle": "建物の状態（参照のみ。営業中の商業と住民を数える）",
    "ledger": "在庫の台帳（参照のみ）",
    "storeSlotUnits": "店舗一軒が売れる数量の上限（バランスデータ）",
    "perResidentPurchase": "住民一人あたりの購買の量（バランスデータ）",
    "scale": "需要バーの基準の規模（バランスデータ）",
    "attractivenessPercent": "都市の魅力（百分率）",
    "affordabilityPercent": "手頃さ（百分率）"
  },
  "処理": [
    "住民数に一人あたりの購買の量を掛け、購買需要とする",
    "営業中の商業ごとに、在庫と店舗の枠の小さい方を足し、既存の有効な供給とする",
    "購買需要から供給を引く"
  ],
  "副作用": {},
  "エラー": { "IllegalArgumentException": "店舗の枠や一人あたりの購買の量が負" },
  "補足": ["不足は負になりうる（供給が多い）。需要バーへの変換は DemandBar で行う", "数量はすべて整数"]
}
*/
final class CommercialDemand(
    private val lifecycle: BuildingLifecycle,
    private val ledger: InventoryLedger,
    private val storeSlotUnits: Long,
    private val perResidentPurchase: Long,
    private val scale: Long,
    private val attractivenessPercent: Int,
    private val affordabilityPercent: Int,
) {
    init {
        // 店舗の枠と購買の量は負にならない
        require(storeSlotUnits >= 0L) { "店舗の枠は 0 以上である必要があります: $storeSlotUnits" }
        require(perResidentPurchase >= 0L) { "一人あたりの購買の量は 0 以上である必要があります: $perResidentPurchase" }
        require(scale >= 1L) { "基準の規模は 1 以上である必要があります: $scale" }
    }

    /*
    {
      "責務": { "shortage": "商品の商業の不足を返す" },
      "処理": ["購買需要を求める", "既存の有効な供給を求める", "需要から供給を引く"],
      "引数": { "good": "商品" },
      "戻り値": { "shortage": "不足（負なら供給が多い）" }
    }
    */
    fun shortage(good: GoodCategory): Long = purchaseDemand() - effectiveSupply(good)

    /*
    {
      "責務": { "purchaseDemand": "住民の購買需要の合計を返す" },
      "処理": ["住民数に一人あたりの購買の量を掛ける"],
      "戻り値": { "demand": "購買需要" }
    }
    */
    private fun purchaseDemand(): Long =
        lifecycle.exportBuildings().sumOf { it.residents.size.toLong() } * perResidentPurchase

    /*
    {
      "責務": { "effectiveSupply": "営業中の商業が商品を売れる量の合計を返す" },
      "処理": ["営業中の商業ごとに、在庫と店舗の枠の小さい方を足す"],
      "引数": { "good": "商品" },
      "戻り値": { "supply": "有効な供給" }
    }
    */
    private fun effectiveSupply(good: GoodCategory): Long =
        lifecycle.exportBuildings()
            .filter { it.use == ZoneUse.COMMERCIAL && it.state == BuildingState.OPERATING }
            .sumOf { minOf(storeSlotUnits, ledger.stockAt(it.id, good)) }

    /*
    {
      "責務": { "bar": "商品の商業の需要バー（0〜100）を返す（DemandBar で正規化する）" },
      "処理": ["商品の不足を求める", "DemandBar で需要バーにする"],
      "引数": { "good": "商品" },
      "戻り値": { "bar": "需要バー（0〜100）" }
    }
    */
    fun bar(good: GoodCategory): Int =
        DemandBar().bar(shortage(good), scale, attractivenessPercent, affordabilityPercent)

    /*
    {
      "責務": { "reason": "商品の商業の需要の理由を、表示用の文字で返す（設計書 §3 の内訳の理由）" },
      "処理": ["不足が正なら商品が不足していると返す", "そうでなければ店舗が多いと返す"],
      "引数": { "good": "商品" },
      "戻り値": { "reason": "理由の文字" }
    }
    */
    fun reason(good: GoodCategory): String =
        if (shortage(good) > 0L) "商品が不足しています" else "店舗が多いです"
}
