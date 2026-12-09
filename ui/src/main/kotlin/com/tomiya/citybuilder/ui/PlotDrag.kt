package com.tomiya.citybuilder.ui

import kotlin.math.max
import kotlin.math.min

/*
{
  "責務": { "PlotDrag": "マウスで囲んだ範囲を、区画の操作の一行（CLI と同じ文法）に直す" },
  "フィールド": {
    "start": "押し始めたセル（押していない時は null）",
    "end": "今のセル（押していない時は null）"
  },
  "処理": [
    "押した所を始点にする",
    "動かした所を終点にする（範囲は始点と終点で決まる）",
    "離した時、範囲の左下と右上を区画の行にする"
  ],
  "補足": ["この型は一行の文字を作るだけ。都市の状態は変えない（入力欄へ入れ、確定は利用者が行う）"]
}
*/
final class PlotDrag {
    private var start: BoardCell? = null
    private var end: BoardCell? = null

    /*
    {
      "責務": { "begin": "押し始めたセルを記録する" },
      "引数": { "cell": "押したセル" }
    }
    */
    fun begin(cell: BoardCell) {
        start = cell
        end = cell
    }

    /*
    {
      "責務": { "drag": "動かした先のセルを記録する（押していない時は何もしない）" },
      "引数": { "cell": "今のセル" }
    }
    */
    fun drag(cell: BoardCell) {
        if (start != null) end = cell
    }

    /*
    {
      "責務": { "finish": "範囲を区画の一行にして、記録を消す" },
      "引数": { "plotId": "区画の番号（1 以上）" },
      "戻り値": { "line": "区画の一行。押していなかった時は null" },
      "副作用": { "状態": "始点と終点を消す" }
    }
    */
    fun finish(plotId: Long): String? {
        val from = start ?: return null
        val to = end ?: return null
        start = null
        end = null
        val x1 = min(from.x, to.x)
        val y1 = min(from.y, to.y)
        val x2 = max(from.x, to.x)
        val y2 = max(from.y, to.y)
        return "区画 $plotId $x1 $y1 $x2 $y2"
    }
}
