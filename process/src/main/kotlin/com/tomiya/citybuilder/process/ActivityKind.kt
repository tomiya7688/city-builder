package com.tomiya.citybuilder.process

/*
{
  "責務": { "ActivityKind": "住民が一日のうちに今いる活動の種類を表す（POPULATION_ECONOMY §2 の生活テンプレートの最初の形）" },
  "フィールド": {
    "HOME": "家にいる（既定）",
    "SCHOOL": "学校で在学している（在学中で、学校の時間帯）",
    "WORK": "職場で働いている（勤務中で、勤務の時間帯）",
    "SHOP": "買い物をしている（買い物の時間帯）"
  },
  "補足": ["通勤と移動の途中の状態は後続。v1 は活動の場所だけを数える"]
}
*/
enum class ActivityKind {
    HOME,
    SCHOOL,
    WORK,
    SHOP,
}
