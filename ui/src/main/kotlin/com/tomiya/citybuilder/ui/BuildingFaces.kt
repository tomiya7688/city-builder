package com.tomiya.citybuilder.ui

import com.badlogic.gdx.graphics.Color

/*
{
  "責務": { "FaceRect": "画面上の矩形（左下の座標と幅・高さ）を表す" },
  "フィールド": {
    "x": "左端の x（ピクセル）",
    "y": "下端の y（ピクセル）",
    "width": "幅（ピクセル）",
    "height": "高さ（ピクセル）"
  }
}
*/
internal final data class FaceRect(val x: Float, val y: Float, val width: Float, val height: Float)

/*
{
  "責務": { "BuildingFaces": "建物の一マスを、2.5D の箱として上面と側面に分けた矩形と、側面の色を求める" },
  "処理": [
    "側面は敷地の底から高さ分だけ立ち上がる矩形にする",
    "上面は側面の上端に乗る矩形にする",
    "側面は上面の色を暗くした色で塗る"
  ],
  "補足": ["描く順は、奥（用紙の上側）の建物から手前へ並べる（呼び出し側の責務）"]
}
*/
internal object BuildingFaces {
    // 建物の高さを、セルの一辺に対する割合で表す
    const val HEIGHT_FACTOR = 0.45f
    // 側面の明るさ（上面の色に掛ける係数）
    const val SIDE_SHADE = 0.6f

    /*
    {
      "責務": { "side": "建物の側面（底から上面の下端まで）の矩形を求める" },
      "引数": {
        "left": "マスの左端の x",
        "bottom": "マスの下端の y",
        "size": "マスの内側の一辺（ピクセル）",
        "cell": "マスの一辺（ピクセル）"
      },
      "戻り値": { "rect": "側面の矩形" }
    }
    */
    fun side(left: Float, bottom: Float, size: Float, cell: Float): FaceRect =
        FaceRect(left, bottom, size, cell * HEIGHT_FACTOR)

    /*
    {
      "責務": { "top": "建物の上面の矩形を求める（側面の上端に乗る）" },
      "引数": {
        "left": "マスの左端の x",
        "bottom": "マスの下端の y",
        "size": "マスの内側の一辺（ピクセル）",
        "cell": "マスの一辺（ピクセル）"
      },
      "戻り値": { "rect": "上面の矩形" }
    }
    */
    fun top(left: Float, bottom: Float, size: Float, cell: Float): FaceRect =
        FaceRect(left, bottom + cell * HEIGHT_FACTOR, size, size)

    /*
    {
      "責務": { "shade": "上面の色から側面の色を作る（暗くする）" },
      "引数": { "color": "上面の色" },
      "戻り値": { "color": "側面の色（不透明度は変えない）" }
    }
    */
    fun shade(color: Color): Color =
        Color(color.r * SIDE_SHADE, color.g * SIDE_SHADE, color.b * SIDE_SHADE, color.a)
}
