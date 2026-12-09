package com.tomiya.citybuilder.process

/*
{
  "責務": { "EconomyBalance": "経済のバランスの数値（期間・枠・購買の量・製造の式）を一つにまとめた値（バランスデータ）" },
  "フィールド": {
    "periodMs": "経済の期間の長さ（ミリ秒、1 以上）",
    "storeSlotUnits": "店舗の枠（0 以上）",
    "productionSlotUnits": "製造の枠（0 以上）",
    "purchaseQuantities": "商品ごとの一人あたりの購買の量",
    "recipes": "製造の式の一覧"
  },
  "処理": ["値を持つだけで、読み込みは EconomyBalanceReader が行う"],
  "副作用": "なし",
  "エラー": { "IllegalArgumentException": "期間が 1 未満、枠が負" },
  "補足": ["数値の調整は設定ファイルだけで行い、計算式は変えない（POPULATION_ECONOMY §4.5）"]
}
*/
final data class EconomyBalance(
    val periodMs: Long,
    val storeSlotUnits: Long,
    val productionSlotUnits: Long,
    val purchaseQuantities: PurchaseQuantities,
    val recipes: List<ProductionRecipe>,
) {
    init {
        // 期間は 1 以上、枠は 0 以上
        require(periodMs >= 1L) { "経済の期間は 1 以上である必要があります: $periodMs" }
        require(storeSlotUnits >= 0L) { "店舗の枠は 0 以上である必要があります: $storeSlotUnits" }
        require(productionSlotUnits >= 0L) { "製造の枠は 0 以上である必要があります: $productionSlotUnits" }
    }
}
