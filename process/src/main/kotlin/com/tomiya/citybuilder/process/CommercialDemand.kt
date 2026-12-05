package com.tomiya.citybuilder.process

/*
{
  "責務": { "CommercialDemand": "商品ごとの商業の不足（購買需要 − 既存の有効な店舗の供給）を求める（POPULATION_ECONOMY §4 の商業の不足）" },
  "フィールド": {
    "lifecycle": "建物の状態（参照のみ。営業中の商業と住民を数える）",
    "ledger": "在庫の台帳（参照のみ）",
    "storeSlotUnits": "店舗一軒が売れる数量の上限（バランスデータ）",
    "perResidentPurchase": "住民一人あたりの購買の量（バランスデータ）"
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
) {
    init {
        // 店舗の枠と購買の量は負にならない
        require(storeSlotUnits >= 0L) { "店舗の枠は 0 以上である必要があります: $storeSlotUnits" }
        require(perResidentPurchase >= 0L) { "一人あたりの購買の量は 0 以上である必要があります: $perResidentPurchase" }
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
}
