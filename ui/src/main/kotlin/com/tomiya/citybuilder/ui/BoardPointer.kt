package com.tomiya.citybuilder.ui

import kotlin.math.floor

/*
{
  "責務": { "BoardCell": "盤面のセル（左下が 0,0）を表す値" },
  "フィールド": { "x": "セルの x（0 始まり）", "y": "セルの y（0 始まり、上向き）" },
  "補足": ["画面の座標から求めたセル。盤面の外には作らない"]
}
*/
final data class BoardCell(val x: Int, val y: Int)

/*
{
  "責務": { "BoardPointer": "画面の座標を、盤面のセルへ直す" },
  "処理": ["セルの一辺と原点で割り、盤面の内側なら一つのセルを返す"],
  "補足": ["描画の配置（BoardGeometry）と同じ式を使うため、見た目と操作がずれない"]
}
*/
object BoardPointer {
    /*
    {
      "責務": { "cellAt": "画面上の点が盤面のどのセルかを求める" },
      "引数": {
        "geometry": "盤面の配置",
        "pointX": "画面の x（左が 0）",
        "pointY": "画面の y（上向きが正）"
      },
      "戻り値": { "cell": "セル。盤面の外なら null" }
    }
    */
    fun cellAt(geometry: BoardGeometry, pointX: Float, pointY: Float): BoardCell? {
        val x = floor((pointX - geometry.originX) / geometry.cell).toInt()
        val y = floor((pointY - geometry.originY) / geometry.cell).toInt()
        if (x !in 0 until geometry.gridWidth || y !in 0 until geometry.gridHeight) return null
        return BoardCell(x, y)
    }
}
