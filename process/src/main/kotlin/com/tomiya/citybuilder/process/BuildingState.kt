package com.tomiya.citybuilder.process

/*
{
  "責務": { "BuildingState": "建物のライフサイクルの状態を表す（WORLD_CONSTRUCTION §6 の一部）" },
  "処理": ["建設中・稼働中・撤去中を区別する"],
  "補足": ["UNDER_CONSTRUCTION は人口・雇用・税収に数えない", "放棄・空室・改修は後の段階で追加する"]
}
*/
enum class BuildingState {
    UNDER_CONSTRUCTION,
    OPERATING,
    DEMOLISHING,
}
