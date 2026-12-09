package com.tomiya.citybuilder.ui

/*
{
  "責務": { "BoardGeometry": "盤面の格子を、画面の決まった範囲に収まる大きさと位置へ直す（セルの一辺と原点）" },
  "フィールド": {
    "cell": "セル一辺のピクセル数（1 以上）",
    "originX": "格子の左下の x",
    "originY": "格子の左下の y（上向きが正）",
    "gridWidth": "格子の幅（セル）",
    "gridHeight": "格子の高さ（セル）"
  },
  "処理": ["セルの左と下の座標を、格子の原点から求める"],
  "補足": ["描画だけに使う。都市の状態は変えない"]
}
*/
final data class BoardGeometry(
    val cell: Float,
    val originX: Float,
    val originY: Float,
    val gridWidth: Int,
    val gridHeight: Int,
) {
    /*
    {
      "責務": { "cellLeft": "セルの x 方向の左端を返す" },
      "引数": { "x": "セルの x（0 始まり）" },
      "戻り値": { "left": "左端のピクセル" }
    }
    */
    fun cellLeft(x: Int): Float = originX + x * cell

    /*
    {
      "責務": { "cellBottom": "セルの下端を返す" },
      "引数": { "y": "セルの y（0 始まり、上向き）" },
      "戻り値": { "bottom": "下端のピクセル" }
    }
    */
    fun cellBottom(y: Int): Float = originY + y * cell

    private companion object {
        // 格子とそれを置く範囲の余白は使わない（範囲いっぱいに合わせる）
        const val MIN_CELL = 1f
    }
}

/*
{
  "責務": { "BoardFit": "格子の大きさを、範囲に収まる最大の整数倍のセルへ合わせる" },
  "処理": [
    "範囲の幅と高さを、格子の幅と高さで割り、小さい方を一辺にする（整数に切り捨て、最低 1）",
    "格子を範囲の中央に置く"
  ],
  "補足": ["範囲が格子より小さくても、一辺は 1 ピクセルを保つ（描画が消えないように）"]
}
*/
object BoardFit {
    /*
    {
      "責務": { "fit": "格子を範囲に収めた時の配置を求める" },
      "引数": {
        "gridWidth": "格子の幅（セル、1 以上）",
        "gridHeight": "格子の高さ（セル、1 以上）",
        "areaLeft": "範囲の左",
        "areaBottom": "範囲の下",
        "areaWidth": "範囲の幅",
        "areaHeight": "範囲の高さ"
      },
      "戻り値": { "geometry": "セルの一辺と格子の原点" },
      "エラー": { "IllegalArgumentException": "格子の幅や高さが 1 未満" }
    }
    */
    fun fit(
        gridWidth: Int,
        gridHeight: Int,
        areaLeft: Float,
        areaBottom: Float,
        areaWidth: Float,
        areaHeight: Float,
    ): BoardGeometry {
        require(gridWidth >= 1 && gridHeight >= 1) { "格子の幅と高さは 1 以上である必要があります: ${gridWidth}x$gridHeight" }
        val byWidth = areaWidth / gridWidth
        val byHeight = areaHeight / gridHeight
        val cell = kotlin.math.floor(minOf(byWidth, byHeight)).coerceAtLeast(1f)
        val originX = areaLeft + (areaWidth - cell * gridWidth) / 2f
        val originY = areaBottom + (areaHeight - cell * gridHeight) / 2f
        return BoardGeometry(cell, originX, originY, gridWidth, gridHeight)
    }
}
