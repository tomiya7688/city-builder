package com.tomiya.citybuilder.process

/*
{
  "責務": { "LayoutState": "都市の配置（道路と敷地）を、保存と復元のために一つの値にまとめる" },
  "フィールド": {
    "horizontalRoads": "東西向きの道路のセル",
    "verticalRoads": "南北向きの道路のセル",
    "plots": "敷地ID → 矩形"
  },
  "処理": ["値を保持する"],
  "補足": ["CityLayout.exportLayout が作り、復元では CityLayout の検査を通して作り直す"]
}
*/
final data class LayoutState(
    val horizontalRoads: Set<CellPos>,
    val verticalRoads: Set<CellPos>,
    val plots: Map<PlotId, PlotRect>,
)
