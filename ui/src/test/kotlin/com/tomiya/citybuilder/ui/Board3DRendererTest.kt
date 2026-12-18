package com.tomiya.citybuilder.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/*
{
  "責務": { "Board3DRendererTest": "盤面の頂点データの組み立て（地面・箱の数と頂点数・高さ・GPU 用の変換）を、GL を使わずに確かめる" },
  "補足": ["GL の描画は試験しない。純粋な部分（buildMeshParts・toGpuVertices・concat）だけを対象にする"]
}
*/
final class Board3DRendererTest {
    /*
    {
      "責務": { "groundVertexCount": "地面の頂点数が cols×rows×6 になる" },
      "処理": ["3×2 の盤面で、[0] の頂点数を比べる"],
      "副作用": {}
    }
    */
    @Test
    fun groundVertexCount() {
        val parts = Board3DRenderer.buildMeshParts(3, 2, { _, _ -> 0 }, 0x808080, 0xB0B0B0)
        assertEquals(3 * 2 * 6, parts[0].size / BoardMeshData.FLOATS_PER_VERTEX)
    }

    /*
    {
      "責務": { "zeroFloorCellMakesNoBox": "段数 0 のセルは箱を作らず、段数 1 以上のセルだけ箱になる" },
      "処理": [
        "全セル段数 0 なら、部品は地面の 1 つだけ",
        "2×2 の盤面で段数 1 のセル 1 つ・段数 0 のセル 3 つなら、箱は 1 つ"
      ],
      "副作用": {}
    }
    */
    @Test
    fun zeroFloorCellMakesNoBox() {
        val allEmpty = Board3DRenderer.buildMeshParts(2, 2, { _, _ -> 0 }, 0x808080, 0xB0B0B0)
        assertEquals(1, allEmpty.size)

        val one = Board3DRenderer.buildMeshParts(
            2, 2,
            { col, row -> if (col == 1 && row == 0) 1 else 0 },
            0x808080, 0xB0B0B0,
        )
        assertEquals(2, one.size)
        assertEquals(18, one[1].size / BoardMeshData.FLOATS_PER_VERTEX)
    }

    /*
    {
      "責務": { "boxCountFollowsBuildings": "箱の数は段数 1 以上のセルの数と一致する" },
      "処理": ["3×3 の盤面で、段数 1 以上のセルが 4 つなら、箱は 4 つ"],
      "副作用": {}
    }
    */
    @Test
    fun boxCountFollowsBuildings() {
        val parts = Board3DRenderer.buildMeshParts(
            3, 3,
            { col, row -> if ((col + row) % 2 == 0 && col < 2 && row < 2) 2 else 0 },
            0x808080, 0xB0B0B0,
        )
        // 建物があるのは (0,0)(1,1) の 2 つ。残りは段数 0 なので箱にならない
        assertEquals(1 + 2, parts.size)
    }

    /*
    {
      "責務": { "boxVertexCountIsFixed": "1 つの箱は段数に依らず 18 頂点で、段数が増えると高さが増える" },
      "処理": [
        "段数 1 と段数 4 の箱の頂点数は、どちらも 18",
        "段数 4 の箱の最大の y は 4.0（段数×1.0）"
      ],
      "副作用": {},
      "補足": "BoardMeshData.buildBox の仕様。段数で増えるのは頂点の高さであり、頂点数ではない"
    }
    */
    @Test
    fun boxVertexCountIsFixedAndHeightGrows() {
        val low = Board3DRenderer.buildMeshParts(1, 1, { _, _ -> 1 }, 0x808080, 0xB0B0B0)[1]
        val high = Board3DRenderer.buildMeshParts(1, 1, { _, _ -> 4 }, 0x808080, 0xB0B0B0)[1]
        assertEquals(18, low.size / BoardMeshData.FLOATS_PER_VERTEX)
        assertEquals(18, high.size / BoardMeshData.FLOATS_PER_VERTEX)

        var maxY = 0f
        for (v in 0 until high.size / BoardMeshData.FLOATS_PER_VERTEX) {
            maxY = maxOf(maxY, high[v * BoardMeshData.FLOATS_PER_VERTEX + 1])
        }
        assertEquals(4f, maxY, 1e-4f)
    }

    /*
    {
      "責務": { "toGpuVerticesAddsAlpha": "9 float の頂点が 10 float になり、位置・法線・色が保たれ、alpha が 1 になる" },
      "処理": [
        "1 頂点（位置 1,2,3・法線 0,1,0・色 0.1,0.2,0.3）を変換する",
        "出力は 10 float で、alpha は 1"
      ],
      "副作用": {}
    }
    */
    @Test
    fun toGpuVerticesAddsAlpha() {
        val input = floatArrayOf(1f, 2f, 3f, 0f, 1f, 0f, 0.1f, 0.2f, 0.3f)
        val out = Board3DRenderer.toGpuVertices(input)
        assertEquals(10, out.size)
        assertEquals(listOf(1f, 2f, 3f, 0f, 1f, 0f, 0.1f, 0.2f, 0.3f), out.take(9))
        assertEquals(1f, out[9])
    }

    /*
    {
      "責務": { "toGpuVerticesRejectsBadLength": "9 の倍数でない長さは例外になる" },
      "副作用": {}
    }
    */
    @Test
    fun toGpuVerticesRejectsBadLength() {
        assertThrows(IllegalArgumentException::class.java) {
            Board3DRenderer.toGpuVertices(FloatArray(8))
        }
    }

    /*
    {
      "責務": { "concatKeepsOrder": "連結は前から順に並び、長さは各部分の合計になる" },
      "副作用": {}
    }
    */
    @Test
    fun concatKeepsOrder() {
        val joined = Board3DRenderer.concat(listOf(floatArrayOf(1f, 2f), floatArrayOf(), floatArrayOf(3f)))
        assertEquals(listOf(1f, 2f, 3f), joined.toList())
        assertTrue(Board3DRenderer.concat(emptyList()).isEmpty())
    }
}
