package com.tomiya.citybuilder.process

/*
{
  "責務": { "BoardPlot": "盤面に描く敷地の一つ（番号、範囲、用途）を表す読み取り専用の値" },
  "フィールド": { "id": "敷地の番号", "rect": "敷地の範囲", "zone": "用途（まだ決めていなければ null）" },
  "補足": ["画面が都市の内部を直接触らないための値。変更はできない"]
}
*/
final data class BoardPlot(
    val id: PlotId,
    val rect: PlotRect,
    val zone: ZoneUse?,
)

/*
{
  "責務": { "BoardBuilding": "盤面に描く建物の一つ（番号、敷地、用途、状態）を表す読み取り専用の値" },
  "フィールド": { "id": "建物の番号", "plot": "建っている敷地", "use": "用途", "state": "建物の状態" },
  "補足": ["画面が都市の内部を直接触らないための値。変更はできない"]
}
*/
final data class BoardBuilding(
    val id: BuildingId,
    val plot: PlotId,
    val use: ZoneUse,
    val state: BuildingState,
)

/*
{
  "責務": { "CityBoardSnapshot": "ある時点の都市の盤面（道路、敷地、建物）を、画面に描くための読み取り専用の値として持つ" },
  "フィールド": {
    "width": "盤面の幅（セル）",
    "height": "盤面の高さ（セル）",
    "roads": "道路が通るセル（横と縦の両方）",
    "plots": "敷地の一覧",
    "buildings": "建物の一覧"
  },
  "補足": ["作った時点の写しであり、後の操作で変わらない"]
}
*/
final data class CityBoardSnapshot(
    val width: Int,
    val height: Int,
    val roads: Set<CellPos>,
    val plots: List<BoardPlot>,
    val buildings: List<BoardBuilding>,
)

/*
{
  "責務": { "CityBoard": "都市の状態から、画面に描く盤面の写しを作る" },
  "処理": [
    "道路のセルを集める",
    "敷地を番号順に並べ、用途を付ける",
    "建物を番号順に並べる"
  ],
  "補足": ["状態は変えない（問い合わせだけを行う）"]
}
*/
object CityBoard {
    /*
    {
      "責務": { "snapshot": "都市から盤面の写しを作る" },
      "引数": { "world": "写しを作る都市" },
      "戻り値": { "board": "盤面の写し" },
      "副作用": { "なし": "問い合わせだけを行う" }
    }
    */
    fun snapshot(world: CityWorld): CityBoardSnapshot {
        val layout = world.parts.layout.exportLayout()
        val roads = layout.horizontalRoads + layout.verticalRoads
        val plots = layout.plots.entries
            .sortedBy { it.key.raw }
            .map { (id, rect) -> BoardPlot(id, rect, world.parts.zoning.zoneOf(id)) }
        val buildings = world.parts.lifecycle.exportBuildings()
            .map { BoardBuilding(it.id, it.plot, it.use, it.state) }
        val terrain = world.parts.layout.terrainGrid()
        return CityBoardSnapshot(terrain.width, terrain.height, roads, plots, buildings)
    }
}
