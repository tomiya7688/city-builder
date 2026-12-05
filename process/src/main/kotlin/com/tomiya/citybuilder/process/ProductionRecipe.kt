package com.tomiya.citybuilder.process

/*
{
  "責務": { "ProductionRecipe": "原料から製品を作る一つの加工の式（POPULATION_ECONOMY §4 の素材の連鎖）" },
  "フィールド": {
    "input": "原料の商品",
    "output": "製品の商品",
    "inputPerOutput": "製品一単位を作るのに使う原料の数量（1 以上）"
  },
  "処理": ["製品の数量から必要な原料を求める"],
  "副作用": {},
  "エラー": { "IllegalArgumentException": "原料と製品が同じ商品、原料の数量が 1 未満" }
}
*/
final data class ProductionRecipe(
    val input: GoodCategory,
    val output: GoodCategory,
    val inputPerOutput: Long,
) {
    init {
        require(input != output) { "原料と製品は別の商品である必要があります: $input" }
        require(inputPerOutput >= 1L) { "原料の数量は 1 以上である必要があります: $inputPerOutput" }
    }
}
