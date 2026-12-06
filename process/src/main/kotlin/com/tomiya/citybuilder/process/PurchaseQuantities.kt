package com.tomiya.citybuilder.process

/*
{
  "責務": { "PurchaseQuantities": "商品ごとの一人あたりの購買の量を持つ（バランスデータ。POPULATION_ECONOMY §4 の未決の値を、既定値で決める）" },
  "フィールド": { "perResident": "商品 → 一人あたりの購買の量（0 以上、全商品を持つ）" },
  "処理": ["全商品の量が揃い、負でないか確かめる", "商品ごとの量を返す"],
  "副作用": {},
  "エラー": { "IllegalArgumentException": "商品が欠けている、量が負" },
  "補足": [
    "既定値は defaults() が返す。調整は数値だけを変え、計算式は変えない",
    "既定値は v1 の見積もりで、実測（バランス検証）で置き換える"
  ]
}
*/
final class PurchaseQuantities(private val perResident: Map<GoodCategory, Long>) {
    init {
        for (good in GoodCategory.values()) {
            require(perResident.containsKey(good)) { "購買の量が欠けています: $good" }
            require(perResident.getValue(good) >= 0L) { "購買の量は 0 以上である必要があります: $good" }
        }
    }

    /*
    {
      "責務": { "perResident": "商品の一人あたりの購買の量を返す" },
      "引数": { "good": "商品" },
      "戻り値": { "quantity": "一人あたりの購買の量" }
    }
    */
    fun perResident(good: GoodCategory): Long = perResident.getValue(good)

    companion object {
        /*
        {
          "責務": { "defaults": "v1 の既定の購買の量を返す" },
          "処理": ["食料は一人一日の基準、日用品は食料より少なく、建材・燃料・工業素材は住民の購買には使わない（0）"],
          "戻り値": { "quantities": "既定の購買の量" }
        }
        */
        fun defaults(): PurchaseQuantities = PurchaseQuantities(
            mapOf(
                GoodCategory.FOOD to 3L,
                GoodCategory.DAILY_GOODS to 2L,
                GoodCategory.BUILDING_MATERIAL to 0L,
                GoodCategory.FUEL to 0L,
                GoodCategory.INDUSTRIAL_MATERIAL to 0L,
            ),
        )
    }
}
