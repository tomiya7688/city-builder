package com.tomiya.citybuilder.ui

/*
{
  "責務": { "BoardMeshData": "3D 風の盤面の地面と建物の箱について、頂点データ（位置・法線・色）の FloatArray を作る純粋な関数を提供する" },
  "処理": [
    "地面は cols×rows 枚の四角形（各 2 三角形）を y=0 に並べ、上向きの法線を付ける",
    "箱は上面・手前の側面（LEFT）・右の側面（RIGHT）の三面（各 2 三角形）を、床から高さ floors×1.0 まで立てる",
    "板は 1 セルの平らな四角形（2 三角形）を、地面の上の高さ TILE_HEIGHT に置く（道路・敷地の色に使う）",
    "色は BoardShading.shade で面の向きと段数に応じた陰影を掛け、0〜1 の r・g・b に直す"
  ],
  "副作用": {},
  "補足": "1 頂点は x, y, z, nx, ny, nz, r, g, b の 9 個の float。1 セル＝1.0 単位、セル (col, row) の中心は (col + 0.5, 0, row + 0.5)。GPU には触れず、配列を作るだけ"
}
*/
internal object BoardMeshData {
    /** 1 頂点を表す float の個数（位置 3・法線 3・色 3）。 */
    internal const val FLOATS_PER_VERTEX = 9

    /** 1 枚の四角形（2 三角形）の頂点数。 */
    internal const val VERTICES_PER_QUAD = 6

    /** 箱を構成する面の数（上面・手前の側面・右の側面）。 */
    internal const val BOX_FACE_COUNT = 3

    /** 1 段の高さ（単位）。 */
    internal const val FLOOR_HEIGHT = 1.0f

    /** 板（タイル）の高さ（単位）。地面と重ならないよう、地面の上に少しだけ浮かせる。 */
    internal const val TILE_HEIGHT = 0.04f

    /** 建物の箱をセルの各辺から内側に寄せる量（セル 1 つ分の割合）。区画の縁が見えるようにする。 */
    internal const val BOX_INSET = 0.15f

    /*
    {
      "責務": { "buildGround": "cols×rows 枚の地面の四角形を、上向きの法線と陰影の付いた色の頂点データにする" },
      "処理": [
        "各セルの四隅を y=0 の四角形として、2 三角形（6 頂点）に分けて書き込む",
        "法線は (0, 1, 0)、色は baseColor を段数 0 の上面の陰影に通したもの"
      ],
      "引数": {
        "cols": "列数（0 以上）",
        "rows": "行数（0 以上）",
        "baseColor": "基準の色（0xRRGGBB）"
      },
      "戻り値": { "vertices": "cols×rows×6 頂点、長さ cols×rows×6×9 の FloatArray" },
      "副作用": {},
      "エラー": {
        "IllegalArgumentException": "cols または rows が負、または baseColor が 0xRRGGBB の範囲外"
      }
    }
    */
    internal fun buildGround(cols: Int, rows: Int, baseColor: Int): FloatArray {
        require(cols >= 0) { "列数は 0 以上である必要があります: $cols" }
        require(rows >= 0) { "行数は 0 以上である必要があります: $rows" }
        val color = shadedColor(baseColor, Face.TOP, 0)
        val normal = floatArrayOf(0f, 1f, 0f)
        val out = FloatArray(cols * rows * VERTICES_PER_QUAD * FLOATS_PER_VERTEX)
        var offset = 0
        for (row in 0 until rows) {
            for (col in 0 until cols) {
                val x0 = col.toFloat()
                val x1 = x0 + 1f
                val z0 = row.toFloat()
                val z1 = z0 + 1f
                offset = putQuad(
                    out, offset,
                    corners = arrayOf(
                        floatArrayOf(x0, 0f, z0),
                        floatArrayOf(x1, 0f, z0),
                        floatArrayOf(x1, 0f, z1),
                        floatArrayOf(x0, 0f, z1),
                    ),
                    normal = normal,
                    color = color,
                )
            }
        }
        return out
    }

    /*
    {
      "責務": { "buildTile": "セル (col, row) の上に置く、平らな 1 セルの板の頂点データを作る" },
      "処理": [
        "板はセルの範囲いっぱいの四角形を、高さ TILE_HEIGHT（0.04）に 2 三角形（6 頂点）で置く",
        "法線は上向き (0, 1, 0)、色は baseColor を段数 0 の上面の陰影に通したもの（地面と同じ）"
      ],
      "引数": {
        "col": "列番号（0 以上）",
        "row": "行番号（0 以上）",
        "baseColor": "板の基準の色（0xRRGGBB）"
      },
      "戻り値": { "vertices": "6 頂点、長さ 6×9 = 54 の FloatArray" },
      "副作用": {},
      "エラー": {
        "IllegalArgumentException": "col または row が負、または baseColor が 0xRRGGBB の範囲外"
      }
    }
    */
    internal fun buildTile(col: Int, row: Int, baseColor: Int): FloatArray {
        require(col >= 0) { "列番号は 0 以上である必要があります: $col" }
        require(row >= 0) { "行番号は 0 以上である必要があります: $row" }
        val x0 = col.toFloat()
        val x1 = x0 + 1f
        val z0 = row.toFloat()
        val z1 = z0 + 1f
        val y = TILE_HEIGHT

        val out = FloatArray(VERTICES_PER_QUAD * FLOATS_PER_VERTEX)
        putQuad(
            out, 0,
            corners = arrayOf(
                floatArrayOf(x0, y, z0),
                floatArrayOf(x1, y, z0),
                floatArrayOf(x1, y, z1),
                floatArrayOf(x0, y, z1),
            ),
            normal = floatArrayOf(0f, 1f, 0f),
            color = shadedColor(baseColor, Face.TOP, 0),
        )
        return out
    }

    /*
    {
      "責務": { "buildBox": "セル (col, row) の床から立つ箱の三面（上面・手前の側面・右の側面）の頂点データを作る" },
      "処理": [
        "箱の床はセルの範囲 (col〜col+1, row〜row+1)、高さは floors×1.0",
        "上面（TOP）は y=高さ、法線 (0, 1, 0)",
        "手前の側面（LEFT）は z=row+1 の面、法線 (0, 0, 1)",
        "右の側面（RIGHT）は x=col+1 の面、法線 (1, 0, 0)",
        "各面の色は BoardShading.shade(baseColor, 面の向き, floors)"
      ],
      "引数": {
        "col": "列番号（0 以上）",
        "row": "行番号（0 以上）",
        "floors": "段数（1 以上）。高さは floors×1.0",
        "baseColor": "基準の色（0xRRGGBB）"
      },
      "戻り値": { "vertices": "3 面×6 頂点＝18 頂点、長さ 18×9 = 162 の FloatArray" },
      "副作用": {},
      "エラー": {
        "IllegalArgumentException": "floors が 1 未満、col または row が負、または baseColor が範囲外"
      },
      "補足": "手前と右の向きは、盤面を手前から見た時に手前が z の大きい側、右が x の大きい側とする"
    }
    */
    internal fun buildBox(col: Int, row: Int, floors: Int, baseColor: Int): FloatArray {
        require(floors >= 1) { "段数は 1 以上である必要があります: $floors" }
        require(col >= 0) { "列番号は 0 以上である必要があります: $col" }
        require(row >= 0) { "行番号は 0 以上である必要があります: $row" }
        // 箱はセルの内側に一回り小さく置き、区画の色の縁を見せる（2D で建物が区画の内側に描かれるのと同じ）
        val x0 = col.toFloat() + BOX_INSET
        val x1 = col.toFloat() + 1f - BOX_INSET
        val z0 = row.toFloat() + BOX_INSET
        val z1 = row.toFloat() + 1f - BOX_INSET
        val top = floors * FLOOR_HEIGHT

        val out = FloatArray(BOX_FACE_COUNT * VERTICES_PER_QUAD * FLOATS_PER_VERTEX)
        var offset = 0
        // 上面（TOP）
        offset = putQuad(
            out, offset,
            corners = arrayOf(
                floatArrayOf(x0, top, z0),
                floatArrayOf(x1, top, z0),
                floatArrayOf(x1, top, z1),
                floatArrayOf(x0, top, z1),
            ),
            normal = floatArrayOf(0f, 1f, 0f),
            color = shadedColor(baseColor, Face.TOP, floors),
        )
        // 手前の側面（LEFT）
        offset = putQuad(
            out, offset,
            corners = arrayOf(
                floatArrayOf(x0, 0f, z1),
                floatArrayOf(x1, 0f, z1),
                floatArrayOf(x1, top, z1),
                floatArrayOf(x0, top, z1),
            ),
            normal = floatArrayOf(0f, 0f, 1f),
            color = shadedColor(baseColor, Face.LEFT, floors),
        )
        // 右の側面（RIGHT）
        putQuad(
            out, offset,
            corners = arrayOf(
                floatArrayOf(x1, 0f, z0),
                floatArrayOf(x1, 0f, z1),
                floatArrayOf(x1, top, z1),
                floatArrayOf(x1, top, z0),
            ),
            normal = floatArrayOf(1f, 0f, 0f),
            color = shadedColor(baseColor, Face.RIGHT, floors),
        )
        return out
    }

    /*
    {
      "責務": { "putQuad": "四隅の四角形を 2 三角形の 6 頂点として配列へ書き込む" },
      "処理": [
        "四隅 0-1-2 と 0-2-3 の順に三角形を作る",
        "各頂点に位置・法線・色の 9 個の float を書く"
      ],
      "引数": {
        "out": "書き込み先の配列",
        "offset": "書き込み開始位置（float の添字）",
        "corners": "四隅の位置（各 3 個の float）、順に並べた 4 点",
        "normal": "法線（3 個の float）",
        "color": "0〜1 に直した色（r, g, b の順、3 個の float）"
      },
      "戻り値": { "next": "書き込んだ後の位置（float の添字）" },
      "副作用": "out の offset から 54 個の float を書き換える",
      "補足": "色は呼び出し側で 0〜1 に直したものを渡す"
    }
    */
    private fun putQuad(
        out: FloatArray,
        offset: Int,
        corners: Array<FloatArray>,
        normal: FloatArray,
        color: FloatArray,
    ): Int {
        // 三角形は 0-1-2 と 0-2-3 の順
        val order = intArrayOf(0, 1, 2, 0, 2, 3)
        var pos = offset
        for (index in order) {
            val p = corners[index]
            out[pos++] = p[0]
            out[pos++] = p[1]
            out[pos++] = p[2]
            out[pos++] = normal[0]
            out[pos++] = normal[1]
            out[pos++] = normal[2]
            out[pos++] = color[0]
            out[pos++] = color[1]
            out[pos++] = color[2]
        }
        return pos
    }

    /*
    {
      "責務": { "shadedColor": "基準の色に面の陰影を掛け、0〜1 の r・g・b の配列にする" },
      "処理": [
        "BoardShading.shade で 0xRRGGBB の陰影色を求める",
        "各成分を 255 で割り、0〜1 の float にする"
      ],
      "引数": {
        "baseColor": "基準の色（0xRRGGBB）",
        "face": "面の向き",
        "floors": "段数（0 以上）"
      },
      "戻り値": { "rgb": "r, g, b の順の 3 個の float（0〜1）" },
      "副作用": {},
      "エラー": {
        "IllegalArgumentException": "BoardShading.shade が返す条件（基準色の範囲外など）"
      }
    }
    */
    private fun shadedColor(baseColor: Int, face: Face, floors: Int): FloatArray {
        val shaded = BoardShading.shade(baseColor, face, floors)
        return floatArrayOf(
            ((shaded shr 16) and 0xFF) / 255f,
            ((shaded shr 8) and 0xFF) / 255f,
            (shaded and 0xFF) / 255f,
        )
    }
}
