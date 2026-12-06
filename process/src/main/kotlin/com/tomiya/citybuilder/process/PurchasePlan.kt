package com.tomiya.citybuilder.process

/*
{
  "責務": { "PurchasePlan": "商品ごとの購買需要を、一人あたりの購買の量から求め、商業の不足を出す（POPULATION_ECONOMY §4 の商業の不足）" },
  "フィールド": {
    "lifecycle": "建物の状態（参照のみ。住民と営業中の商業を数える）",
    "ledger": "在庫の台帳（参照のみ）",
    "storeSlotUnits": "店舗一軒が売れる数量の上限（バランスデータ）",
    "quantities": "商品ごとの一人あたりの購買の量"
  },
  "処理": [
    "購買需要を住民数に一人あたりの量を掛けて求める",
    "営業中の商業ごとに、在庫と店舗の枠の小さい方を足して有効な供給とする",
    "需要から供給を引く"
  ],
  "副作用": {},
  "エラー": { "IllegalArgumentException": "店舗の枠が負" },
  "補足": ["不足は負になりうる（供給が多い）", "商品ごとの量を変えるだけで、計算式は変わらない"]
}
*/
final class PurchasePlan(
    private val lifecycle: BuildingLifecycle,
    private val ledger: InventoryLedger,
    private val storeSlotUnits: Long,
    private val quantities: PurchaseQuantities,
    private val growth: BuildingGrowth? = null,
) {
    init {
        require(storeSlotUnits >= 0L) { "店舗の枠は 0 以上である必要があります: $storeSlotUnits" }
    }

    /*
    {
      "責務": { "demand": "商品の購買需要を返す" },
      "処理": ["住民数を数え、一人あたりの量を掛ける"],
      "引数": { "good": "商品" },
      "戻り値": { "demand": "購買需要" }
    }
    */
    fun demand(good: GoodCategory): Long =
        lifecycle.exportBuildings().sumOf { it.residents.size.toLong() } * quantities.perResident(good)

    /*
    {
      "責務": { "supply": "営業中の商業が商品を売れる量の合計を返す" },
      "処理": ["営業中の商業ごとに、在庫と店舗の枠の小さい方を足す"],
      "引数": { "good": "商品" },
      "戻り値": { "supply": "有効な供給" }
    }
    */
    fun supply(good: GoodCategory): Long =
        lifecycle.exportBuildings()
            .filter { it.use == ZoneUse.COMMERCIAL && it.state == BuildingState.OPERATING }
            .sumOf { minOf(growth?.scaled(it.id, storeSlotUnits) ?: storeSlotUnits, ledger.stockAt(it.id, good)) }

    /*
    {
      "責務": { "shortage": "商品の商業の不足（需要 − 有効な供給）を返す" },
      "引数": { "good": "商品" },
      "戻り値": { "shortage": "不足（負なら供給が多い）" }
    }
    */
    fun shortage(good: GoodCategory): Long = demand(good) - supply(good)
}
