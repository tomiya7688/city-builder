package com.tomiya.citybuilder.process

/*
{
  "責務": { "GoodCategory": "供給網で数える商品の種類を表す（POPULATION_ECONOMY §4 の商品カテゴリの最初の二つ）" },
  "フィールド": {
    "FOOD": "食料",
    "DAILY_GOODS": "日用品"
  },
  "補足": ["建材・燃料・工業素材は工業の段階で加える", "商品の保存は後続"]
}
*/
enum class GoodCategory {
    FOOD,
    DAILY_GOODS,
}
