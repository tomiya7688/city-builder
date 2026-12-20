package com.tomiya.citybuilder.ui

import kotlin.math.roundToInt

/*
{
  "責務": { "Face": "建物の面の向き（上面・左の側面・右の側面）を表す" },
  "値": {
    "TOP": "上面",
    "LEFT": "左の側面",
    "RIGHT": "右の側面"
  },
  "副作用": {},
  "補足": "面の向きごとに、基準の色に掛ける明るさの係数が決まる"
}
*/
internal enum class Face { TOP, LEFT, RIGHT }

/*
{
  "責務": { "BoardShading": "3D 風の見た目のための陰影の係数と色の計算を、純粋な関数として提供する" },
  "処理": [
    "面の向きごとの基準係数（上面 1.0、左 0.78、右 0.62）を返す",
    "上面だけ、段数に応じて係数を少しずつ明るくする（段数 1 ごとに +4%、上限は +30%）",
    "基準の色の各成分に係数を掛け、0〜255 に収めて 0xRRGGBB に戻す"
  ],
  "副作用": {},
  "補足": "描画の配線は行わず、計算だけを担う。既存の描画コードからは参照しない"
}
*/
internal object BoardShading {
    /** 上面の基準係数。 */
    internal const val TOP_FACTOR = 1.0

    /** 左の側面の基準係数。 */
    internal const val LEFT_FACTOR = 0.78

    /** 右の側面の基準係数。 */
    internal const val RIGHT_FACTOR = 0.62

    /** 段数 1 ごとに上面へ足す明るさ（%）。 */
    internal const val BOOST_PERCENT_PER_FLOOR = 2

    /** 上面へ足す明るさの上限（%）。隣り合う区画の色差を面の陰影で消さないため、+30% から半分にする。 */
    internal const val MAX_BOOST_PERCENT = 15

    /*
    {
      "責務": { "shade": "基準の色に面の向きと段数に応じた明るさを掛けた色を返す" },
      "処理": [
        "基準の色を赤・緑・青の成分に分ける",
        "面の向きと段数から係数を求め、各成分に掛けて四捨五入する",
        "各成分を 0〜255 に収めて 0xRRGGBB に組み直す"
      ],
      "引数": {
        "base": "基準の色（0xRRGGBB、0〜0xFFFFFF）",
        "face": "面の向き",
        "floors": "建物の段数（0 以上）"
      },
      "戻り値": { "color": "陰影を掛けた色（0xRRGGBB）" },
      "副作用": {},
      "エラー": {
        "IllegalArgumentException": "base が 0〜0xFFFFFF の範囲外、または floors が負"
      }
    }
    */
    internal fun shade(base: Int, face: Face, floors: Int): Int {
        require(base in 0..0xFFFFFF) { "基準の色は 0〜0xFFFFFF である必要があります: $base" }
        require(floors >= 0) { "段数は 0 以上である必要があります: $floors" }
        val factor = factor(face, floors)
        // 成分ごとに係数を掛け、0〜255 に収めてから合成する
        val red = scaleChannel((base shr 16) and 0xFF, factor)
        val green = scaleChannel((base shr 8) and 0xFF, factor)
        val blue = scaleChannel(base and 0xFF, factor)
        return (red shl 16) or (green shl 8) or blue
    }

    /*
    {
      "責務": { "factor": "面の向きと段数から、基準の色に掛ける係数を求める" },
      "処理": [
        "上面は段数に応じた明るさを足す（上限あり）",
        "左・右の側面は基準係数をそのまま返す"
      ],
      "引数": {
        "face": "面の向き",
        "floors": "建物の段数（0 以上）"
      },
      "戻り値": { "factor": "明るさの係数（1.0 以上の上面、側面は基準値）" },
      "副作用": {},
      "補足": "段数の計算は整数の割合で行い、浮動小数の誤差を避ける"
    }
    */
    internal fun factor(face: Face, floors: Int): Double = when (face) {
        Face.TOP -> TOP_FACTOR + topBoostPercent(floors) / 100.0
        Face.LEFT -> LEFT_FACTOR
        Face.RIGHT -> RIGHT_FACTOR
    }

    /*
    {
      "責務": { "topBoostPercent": "段数に応じて上面へ足す明るさ（%）を、上限以内で求める" },
      "処理": [
        "段数に 1 段あたりの割合を掛ける",
        "上限を超えたら上限に揃える"
      ],
      "引数": { "floors": "建物の段数（0 以上）" },
      "戻り値": { "percent": "足す明るさ（0〜30 の整数、%）" },
      "副作用": {},
      "補足": "段数が極端に多くても、整数の乗算で溢れないよう上限を先に比べる"
    }
    */
    private fun topBoostPercent(floors: Int): Int {
        // 段数が大きいと乗算が溢れうるので、上限と比べてから掛けない
        // 7 段までは 28% 以下で上限に届かない。8 段以上は 32% 以上になるので上限に揃える
        if (floors > MAX_BOOST_PERCENT / BOOST_PERCENT_PER_FLOOR) return MAX_BOOST_PERCENT
        return floors * BOOST_PERCENT_PER_FLOOR
    }

    /*
    {
      "責務": { "scaleChannel": "一つの成分に係数を掛け、0〜255 の整数にする" },
      "処理": [
        "成分に係数を掛けて四捨五入する",
        "0 未満は 0、255 を超えたら 255 に収める"
      ],
      "引数": {
        "channel": "成分の値（0〜255）",
        "factor": "明るさの係数"
      },
      "戻り値": { "value": "0〜255 の成分の値" },
      "副作用": {},
      "補足": "係数が 1.0 のときは元の値をそのまま返す"
    }
    */
    private fun scaleChannel(channel: Int, factor: Double): Int =
        (channel * factor).roundToInt().coerceIn(0, 255)
}
