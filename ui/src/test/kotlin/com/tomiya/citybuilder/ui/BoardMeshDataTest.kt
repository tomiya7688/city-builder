package com.tomiya.citybuilder.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

/*
{
  "責務": { "BoardMeshDataTest": "地面と箱の頂点数・配列の長さ・高さ・例外・陰影の色を確かめる" }
}
*/
final class BoardMeshDataTest {
    /*
    {
      "責務": { "groundVertexCountAndLength": "地面の頂点数と配列の長さが cols×rows×6、cols×rows×6×9 になる" },
      "処理": ["3×2 の地面を作り、頂点数と配列の長さを比べる"],
      "副作用": {}
    }
    */
    @Test
    fun groundVertexCountAndLength() {
        val mesh = BoardMeshData.buildGround(3, 2, 0x808080)
        assertEquals(3 * 2 * 6 * 9, mesh.size)
        assertEquals(3 * 2 * 6, mesh.size / 9)
    }

    /*
    {
      "責務": { "boxVertexCountAndLength": "箱の頂点数が 18、配列の長さが 162 になる" },
      "処理": ["段数 3 の箱を作り、頂点数と配列の長さを比べる"],
      "副作用": {}
    }
    */
    @Test
    fun boxVertexCountAndLength() {
        val mesh = BoardMeshData.buildBox(1, 2, 3, 0x3A7BD5)
        assertEquals(18, mesh.size / 9)
        assertEquals(18 * 9, mesh.size)
    }

    /*
    {
      "責務": { "boxTopYMatchesFloors": "箱の上面（先頭 6 頂点）の y が段数 × 1.0 と一致する" },
      "処理": [
        "段数 4 の箱の上面 6 頂点の y を取り出す",
        "すべての y が 4.0 であることを確かめる"
      ],
      "副作用": {}
    }
    */
    @Test
    fun boxTopYMatchesFloors() {
        val mesh = BoardMeshData.buildBox(0, 0, 4, 0x3A7BD5)
        for (vertex in 0 until 6) {
            assertEquals(4.0f, mesh[vertex * 9 + 1], 1e-6f)
        }
    }

    /*
    {
      "責務": { "zeroFloorsIsRejected": "段数が 0 の箱は IllegalArgumentException になる" },
      "処理": ["段数 0 で箱を作ろうとし、例外が出ることを確かめる"],
      "副作用": {}
    }
    */
    @Test
    fun zeroFloorsIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            BoardMeshData.buildBox(0, 0, 0, 0x3A7BD5)
        }
    }

    /*
    {
      "責務": { "boxTopColorMatchesShading": "箱の上面の色が BoardShading.shade(base, TOP, floors) と 0.005 以内で一致する" },
      "処理": [
        "段数 5 の箱の上面 6 頂点の r・g・b を取り出す",
        "BoardShading.shade の結果を 0〜1 に直し、誤差 0.005 以内で比べる"
      ],
      "副作用": {}
    }
    */
    @Test
    fun boxTopColorMatchesShading() {
        val base = 0x3A7BD5
        val floors = 5
        val mesh = BoardMeshData.buildBox(2, 3, floors, base)
        val expected = BoardShading.shade(base, Face.TOP, floors)
        val expectedRgb = floatArrayOf(
            ((expected shr 16) and 0xFF) / 255f,
            ((expected shr 8) and 0xFF) / 255f,
            (expected and 0xFF) / 255f,
        )
        for (vertex in 0 until 6) {
            for (channel in 0 until 3) {
                val actual = mesh[vertex * 9 + 6 + channel]
                assertTrue(abs(actual - expectedRgb[channel]) <= 0.005f) {
                    "頂点 $vertex の成分 $channel: 期待 ${expectedRgb[channel]}, 実際 $actual"
                }
            }
        }
    }

    /*
    {
      "責務": { "groundCellCenterIsInsideCell": "地面の 2 番目のセル (1, 0) の頂点が、そのセルの範囲と y=0 に収まる" },
      "処理": [
        "2×1 の地面の 2 番目のセルの最初の三角形の頂点を取り出す",
        "x は 1〜2、z は 0〜1、y は 0、法線は (0, 1, 0) であることを確かめる"
      ],
      "副作用": {}
    }
    */
    @Test
    fun groundCellCenterIsInsideCell() {
        val mesh = BoardMeshData.buildGround(2, 1, 0x808080)
        // セル (1, 0) は 2 番目のセルなので、頂点は 6 頂点目から始まる
        val start = 6 * 9
        for (vertex in 0 until 6) {
            val base = start + vertex * 9
            val x = mesh[base]
            val y = mesh[base + 1]
            val z = mesh[base + 2]
            assertTrue(x in 1f..2f && z in 0f..1f) { "頂点 $vertex の位置が範囲外: ($x, $z)" }
            assertEquals(0f, y, 1e-6f)
            assertEquals(0f, mesh[base + 3], 1e-6f)
            assertEquals(1f, mesh[base + 4], 1e-6f)
            assertEquals(0f, mesh[base + 5], 1e-6f)
        }
    }

    /*
    {
      "責務": { "negativeColsIsRejected": "列数が負の地面は IllegalArgumentException になる" },
      "処理": ["cols に -1 を渡し、例外が出ることを確かめる"],
      "副作用": {}
    }
    */
    @Test
    fun negativeColsIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            BoardMeshData.buildGround(-1, 2, 0x808080)
        }
    }

    /*
    {
      "責務": { "tileVertexCountAndLength": "板の頂点数が 6、配列の長さが 54 になる" },
      "処理": ["1 セルの板を作り、頂点数と配列の長さを比べる"],
      "副作用": {}
    }
    */
    @Test
    fun tileVertexCountAndLength() {
        val tile = BoardMeshData.buildTile(2, 1, 0x808080)
        assertEquals(6, tile.size / 9)
        assertEquals(6 * 9, tile.size)
    }

    /*
    {
      "責務": { "tileHeightIsTileHeight": "板の全頂点の y が TILE_HEIGHT（0.04）と一致する" },
      "処理": ["板の 6 頂点の y を取り出し、0.04 であることを確かめる"],
      "副作用": {}
    }
    */
    @Test
    fun tileHeightIsTileHeight() {
        val tile = BoardMeshData.buildTile(0, 0, 0x808080)
        assertEquals(0.04f, BoardMeshData.TILE_HEIGHT, 1e-6f)
        for (vertex in 0 until 6) {
            assertEquals(0.04f, tile[vertex * 9 + 1], 1e-6f)
        }
    }

    /*
    {
      "責務": { "tileNormalIsUp": "板の全頂点の法線が上向き (0, 1, 0) になる" },
      "処理": ["板の 6 頂点の法線の 3 成分を取り出し、(0, 1, 0) であることを確かめる"],
      "副作用": {}
    }
    */
    @Test
    fun tileNormalIsUp() {
        val tile = BoardMeshData.buildTile(3, 4, 0x808080)
        for (vertex in 0 until 6) {
            val base = vertex * 9
            assertEquals(0f, tile[base + 3], 1e-6f)
            assertEquals(1f, tile[base + 4], 1e-6f)
            assertEquals(0f, tile[base + 5], 1e-6f)
        }
    }

    /*
    {
      "責務": { "tileCellRangeIsInsideCell": "板は (col, row) のセルの範囲（x は col〜col+1、z は row〜row+1）に収まる" },
      "処理": ["セル (2, 1) の板の全頂点の x と z を取り出し、範囲に収まることを確かめる"],
      "副作用": {}
    }
    */
    @Test
    fun tileCellRangeIsInsideCell() {
        val tile = BoardMeshData.buildTile(2, 1, 0x808080)
        for (vertex in 0 until 6) {
            val x = tile[vertex * 9]
            val z = tile[vertex * 9 + 2]
            assertTrue(x in 2f..3f && z in 1f..2f) { "頂点 $vertex の位置が範囲外: ($x, $z)" }
        }
    }

    /*
    {
      "責務": { "tileRejectsNegativeIndex": "列または行が負の板は IllegalArgumentException になる" },
      "処理": ["col に -1、row に -1 を渡し、どちらも例外が出ることを確かめる"],
      "副作用": {}
    }
    */
    @Test
    fun tileRejectsNegativeIndex() {
        assertThrows(IllegalArgumentException::class.java) {
            BoardMeshData.buildTile(-1, 0, 0x808080)
        }
        assertThrows(IllegalArgumentException::class.java) {
            BoardMeshData.buildTile(0, -1, 0x808080)
        }
    }
}
