package com.tomiya.citybuilder.process

/*
{
  "責務": { "Building": "建物一つの状態（敷地・用途・状態・完成予定・住民）を表す値" },
  "フィールド": {
    "id": "建物ID",
    "plot": "占有する敷地（v1では敷地全体を一つの建物が使う）",
    "use": "建物の用途（敷地の用途と一致する）",
    "state": "ライフサイクルの状態",
    "endsAtMs": "建設の完了予定時刻（建設中のみ意味を持つ）",
    "residents": "住んでいる住民の集合（住宅のみ）"
  },
  "処理": ["値を保持する", "住民の集合を複製して返す"],
  "補足": ["状態の変更はBuildingLifecycleだけが行う", "住民の人数の上限（定員）は後の段階で追加する"]
}
*/
final data class Building(
    val id: BuildingId,
    val plot: PlotId,
    val use: ZoneUse,
    val state: BuildingState,
    val endsAtMs: Long,
    val residents: Set<CitizenId>,
)
