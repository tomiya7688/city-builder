package com.tomiya.citybuilder.process

/*
{
  "責務": { "GoodCategory": "供給網で数える商品の種類を表す（POPULATION_ECONOMY §4 の商品カテゴリの最初の二つ）" },
  "フィールド": {
    "FOOD": "食料",
    "DAILY_GOODS": "日用品",
    "BUILDING_MATERIAL": "建材",
    "FUEL": "燃料",
    "INDUSTRIAL_MATERIAL": "工業素材"
  },
  "補足": ["五つの商品は v1 の標準（POPULATION_ECONOMY §4）", "商品の保存は版4の在庫の行で行う（名前で書く）"]
}
*/
enum class GoodCategory {
    FOOD,
    DAILY_GOODS,
    BUILDING_MATERIAL,
    FUEL,
    INDUSTRIAL_MATERIAL,
}
