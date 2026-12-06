package com.tomiya.citybuilder.process

/*
{
  "責務": { "Manufacturing": "営業中の工業が、加工の式に従って原料を製品に変える（POPULATION_ECONOMY §4 の素材の連鎖）" },
  "フィールド": {
    "lifecycle": "建物の状態（参照のみ。営業中の工業を数える）",
    "ledger": "在庫の台帳（原料を使い、製品を入れる）",
    "recipes": "加工の式の一覧（順序は呼び出し順で、同じ入力は同じ結果になる）",
    "productionSlotUnits": "工場一棟が一歩で作れる製品の数量の上限（バランスデータ）",
    "growth": "建物の成長（無ければレベル 1 と同じ。参照のみ）"
  },
  "処理": [
    "営業中の工業を建物IDの昇順に並べる",
    "式ごとに、在庫の原料と生産の枠から作れる数量を求める",
    "原料を使い、製品を入れる"
  ],
  "副作用": { "ledger": "原料が減り、製品が増える" },
  "エラー": { "IllegalArgumentException": "生産の枠が負" },
  "補足": ["原料が足りなければ作らない（負の在庫を作らない）", "工場の枠を一歩の上限にする"]
}
*/
final class Manufacturing(
    private val lifecycle: BuildingLifecycle,
    private val ledger: InventoryLedger,
    private val recipes: List<ProductionRecipe>,
    private val productionSlotUnits: Long,
    private val growth: BuildingGrowth? = null,
) {
    init {
        require(productionSlotUnits >= 0L) { "生産の枠は 0 以上である必要があります: $productionSlotUnits" }
    }

    /*
    {
      "責務": { "runStep": "営業中の工業で、加工の式を一歩分だけ行い、作った製品の数量を返す" },
      "処理": [
        "営業中の工業を建物IDの昇順に並べる",
        "工業ごとに、式の順に作れる数量を求めて、原料を使い製品を入れる"
      ],
      "戻り値": { "produced": "作った製品の数量の合計" },
      "副作用": { "ledger": "原料が減り、製品が増える" }
    }
    */
    fun runStep(): Long {
        var produced = 0L
        val factories = lifecycle.exportBuildings()
            .filter { it.use == ZoneUse.INDUSTRIAL && it.state == BuildingState.OPERATING }
            .map { it.id }
            .sortedBy { it.raw }
        for (factory in factories) {
            for (recipe in recipes) {
                val byStock = ledger.stockAt(factory, recipe.input) / recipe.inputPerOutput
                val slot = growth?.scaled(factory, productionSlotUnits) ?: productionSlotUnits
                val amount = minOf(slot, byStock)
                if (amount < 1L) continue
                ledger.consume(factory, recipe.input, amount * recipe.inputPerOutput)
                ledger.deposit(factory, recipe.output, amount)
                produced += amount
            }
        }
        return produced
    }
}
