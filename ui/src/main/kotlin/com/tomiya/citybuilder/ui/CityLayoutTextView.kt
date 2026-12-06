package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.CellPos
import com.tomiya.citybuilder.process.CityLayout

/*
{
  "責務": { "CityLayoutTextView": "道路と敷地の配置を、文字の地図として表示用に組み立てる（読み取りのみ）" },
  "フィールド": { "layout": "表示元の配置（参照のみ、変更しない）" },
  "処理": ["地形の範囲を順に走査する", "各セルに水・道路・敷地・空地の記号を割り当てる", "行ごとに連結して返す"],
  "副作用": {},
  "補足": ["Processの状態を変更しない", "Dataへは依存しない", "描画の第一歩。画面の描画はこの投影を元に後で行う"]
}
*/
final class CityLayoutTextView(private val layout: CityLayout) {

    /*
    {
      "責務": { "render": "配置を文字の地図にする（上の行が北、左が西）" },
      "処理": ["地形の範囲を上から下へ走査する", "各セルの記号を決める", "行ごとに文字列にする"],
      "戻り値": { "map": "改行で区切った地図の文字列" }
    }
    */
    fun render(): String {
        val terrain = layout.terrainGrid()
        val roads = layout.roadCells()
        val owners = layout.plotCellOwners()
        val rows = (terrain.height - 1 downTo 0).map { y ->
            (0 until terrain.width).joinToString("") { x -> symbolOf(CellPos(x, y), terrain.isWater(CellPos(x, y)), roads, owners) }
        }
        return rows.joinToString("\n")
    }

    /*
    {
      "責務": { "symbolOf": "セルの表示記号を決める" },
      "処理": ["水域なら波線、道路なら#、敷地なら敷地ごとの英字、それ以外は空地の点を返す"],
      "引数": { "cell": "セル", "water": "水域か", "roads": "道路のセル", "owners": "敷地の持ち主" },
      "戻り値": { "symbol": "表示する一文字" }
    }
    */
    private fun symbolOf(
        cell: CellPos,
        water: Boolean,
        roads: Set<CellPos>,
        owners: Map<CellPos, com.tomiya.citybuilder.process.PlotId>,
    ): String = when {
        water -> "~"
        cell in roads -> "#"
        owners.containsKey(cell) -> ('A' + ((owners.getValue(cell).raw - 1) % 26).toInt()).toString()
        else -> "."
    }
}
