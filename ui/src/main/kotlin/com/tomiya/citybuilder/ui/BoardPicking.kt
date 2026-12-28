package com.tomiya.citybuilder.ui

import com.badlogic.gdx.graphics.Camera
import com.badlogic.gdx.math.Vector3
import kotlin.math.abs
import kotlin.math.floor

/*
{
  "責務": { "BoardPicking": "画面の点が、高さ 0 の地面のどのセルに当たるかを求める" },
  "処理": ["画面の点から光線を作り、y＝0 の平面との交点の x と z をセルに直す"],
  "補足": [
    "1 セル＝1.0 単位。セル (col, row) は x が [col, col+1)、z が [row, row+1) の範囲",
    "描画の配線はしない。純粋な計算だけを行う"
  ]
}
*/
object BoardPicking {
    // 光線の方向の y 成分がこの値より小さい時は、平面と平行とみなす
    private const val PARALLEL_EPSILON = 1e-6f

    /*
    {
      "責務": { "cellAt": "画面上の点が地面のどのセルに当たるかを求める" },
      "処理": [
        "camera の光線を作る",
        "光線が y＝0 の平面と平行、または交点が裏側（距離が負）なら null",
        "交点の x と z を床で割り、盤面の内側なら (col, row) を返す"
      ],
      "引数": {
        "camera": "画面の点から光線を作るカメラ",
        "screenX": "画面の x（左が 0）",
        "screenY": "画面の y（上が 0）",
        "cols": "盤面の列数（0 以上）",
        "rows": "盤面の行数（0 以上）"
      },
      "戻り値": { "Pair": "(col, row)。当たらない・盤面の外なら null" },
      "副作用": "なし（camera の状態を読むだけ）",
      "補足": ["交点の計算は光線の origin と direction から手で求める"]
    }
    */
    fun cellAt(camera: Camera, screenX: Int, screenY: Int, cols: Int, rows: Int): Pair<Int, Int>? {
        // 画面の点から光線を作り、地面との交点を求める
        val ray = camera.getPickRay(screenX.toFloat(), screenY.toFloat())
        val hit = intersectGround(ray.origin, ray.direction) ?: return null
        return toCell(hit, cols, rows)
    }

    /*
    {
      "責務": { "intersectGround": "光線と y＝0 の平面の交点を求める" },
      "処理": [
        "方向の y 成分が 0 に近ければ平行として null",
        "交点までの距離 t＝-origin.y / direction.y を求める",
        "t が負（交点が光線の後ろ）または NaN なら null",
        "origin と direction から交点の座標を求める"
      ],
      "引数": {
        "origin": "光線の起点",
        "direction": "光線の方向（正規化済み）"
      },
      "戻り値": { "Vector3": "交点の座標（y は 0）。交わらないなら null" },
      "副作用": "なし",
      "補足": ["NaN の比較は false になるため、「距離が 0 以上」の形で判定して NaN も null にする"]
    }
    */
    private fun intersectGround(origin: Vector3, direction: Vector3): Vector3? {
        if (abs(direction.y) < PARALLEL_EPSILON) return null
        val distance = -origin.y / direction.y
        if (!(distance >= 0f)) return null
        return Vector3(
            origin.x + direction.x * distance,
            0f,
            origin.z + direction.z * distance,
        )
    }

    /*
    {
      "責務": { "toCell": "地面上の交点を、盤面のセルの番号へ直す" },
      "処理": [
        "x を床で割って col、z を床で割って row を求める",
        "盤面（cols×rows）の範囲に入らなければ null"
      ],
      "引数": {
        "hit": "地面上の交点（x と z を使う）",
        "cols": "盤面の列数",
        "rows": "盤面の行数"
      },
      "戻り値": { "Pair": "(col, row)。盤面の外なら null" },
      "副作用": "なし",
      "補足": ["範囲は半開区間。x＝col+1 ちょうどは次のセルに属する"]
    }
    */
    private fun toCell(hit: Vector3, cols: Int, rows: Int): Pair<Int, Int>? {
        val col = floor(hit.x).toInt()
        val row = floor(hit.z).toInt()
        if (col !in 0 until cols || row !in 0 until rows) return null
        return Pair(col, row)
    }
}
