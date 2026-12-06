package com.tomiya.citybuilder.process

/*
{
  "責務": { "BuildingState": "建物のライフサイクルの状態を表す（WORLD_CONSTRUCTION §6 の一部）" },
  "処理": ["建設中・稼働中・撤去中を区別する"],
  "補足": ["UNDER_CONSTRUCTION は人口・雇用・税収に数えない", "VACANT は住宅の住民がいなくなった建物（空室）。稼働には数えない（稼働低下の扱いは後続）。ABANDONED は空室が長く続いて放棄された建物。順序番号は保存形式の一部なので末尾に追加する", "RENOVATING は改修中。稼働を止めるので、勤務者は失い、店舗と職場の閉鎖に数える（POPULATION_ECONOMY §2）。序数は末尾に追加したので、既存の保存は読める"]
}
*/
enum class BuildingState {
    UNDER_CONSTRUCTION,
    OPERATING,
    DEMOLISHING,
    VACANT,
    ABANDONED,
    RENOVATING,
}
