package com.tomiya.citybuilder.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import com.tomiya.citybuilder.process.BuildingState
import com.tomiya.citybuilder.process.ZoneUse

/*
{
  "責務": { "Board3DRendererTest": "盤面の頂点データの組み立て（地面・板・箱の数と頂点数・色の取り方・高さ・GPU 用の変換）を、GL を使わずに確かめる" },
  "補足": ["GL の描画は試験しない。純粋な部分（buildTiles・buildBuildings・toGpuVertices・concat）だけを対象にする"]
}
*/
final class Board3DRendererTest {
    /*
    {
      "責務": { "groundVertexCount": "地面の頂点数が cols×rows×6 になる" },
      "処理": ["3×2 の地面の頂点数を比べる"],
      "副作用": {}
    }
    */
    @Test
    fun groundVertexCount() {
        val ground = BoardMeshData.buildGround(3, 2, 0x808080)
        assertEquals(3 * 2 * 6, ground.size / BoardMeshData.FLOATS_PER_VERTEX)
    }

    /*
    {
      "責務": { "tilesSkipCellsWithoutColor": "色が 0 のセルは板を作らず、色のあるセルだけ板（6 頂点）になる" },
      "処理": [
        "全セルの色が 0 なら、板は空",
        "2×2 の盤面で (0,0) と (1,1) だけ色があるなら、板は 2 枚（24 頂点）"
      ],
      "副作用": {}
    }
    */
    @Test
    fun tilesSkipCellsWithoutColor() {
        val none = Board3DRenderer.buildTiles(2, 2, { _, _ -> Board3DRenderer.NO_TILE })
        assertTrue(none.isEmpty())

        val two = Board3DRenderer.buildTiles(
            2, 2,
            { col, row -> if (col == row) 0x808080 else Board3DRenderer.NO_TILE },
        )
        assertEquals(2 * 6, two.size / BoardMeshData.FLOATS_PER_VERTEX)
    }

    /*
    {
      "責務": { "tileColorComesFromCallback": "板の頂点の色は tileColorAt が返した色の陰影（BoardMeshData.buildTile）と一致する" },
      "処理": ["1×1 の盤面で、板の色を渡して buildTiles の結果と buildTile の結果を比べる"],
      "副作用": {}
    }
    */
    @Test
    fun tileColorComesFromCallback() {
        val color = 0x2E7D32
        val tiles = Board3DRenderer.buildTiles(1, 1, { _, _ -> color })
        assertEquals(BoardMeshData.buildTile(0, 0, color).toList(), tiles.toList())
    }

    /*
    {
      "責務": { "zeroFloorCellMakesNoBox": "段数 0 のセルは箱を作らず、段数 1 以上のセルだけ箱になる" },
      "処理": [
        "全セル段数 0 なら、箱は空",
        "2×2 の盤面で段数 1 のセル 1 つ・段数 0 のセル 3 つなら、箱は 1 つ（18 頂点）"
      ],
      "副作用": {}
    }
    */
    @Test
    fun zeroFloorCellMakesNoBox() {
        val allEmpty = Board3DRenderer.buildBuildings(2, 2, { _, _ -> 0 }, { _, _ -> 0xB0B0B0 })
        assertTrue(allEmpty.isEmpty())

        val one = Board3DRenderer.buildBuildings(
            2, 2,
            { col, row -> if (col == 1 && row == 0) 1 else 0 },
            { _, _ -> 0xB0B0B0 },
        )
        assertEquals(18, one.size / BoardMeshData.FLOATS_PER_VERTEX)
    }

    /*
    {
      "責務": { "boxCountFollowsBuildings": "箱の数は段数 1 以上のセルの数と一致する" },
      "処理": ["3×3 の盤面で、段数 1 以上のセルが 2 つなら、箱の頂点は 2 箱分（36 頂点）"],
      "副作用": {}
    }
    */
    @Test
    fun boxCountFollowsBuildings() {
        val boxes = Board3DRenderer.buildBuildings(
            3, 3,
            { col, row -> if ((col + row) % 2 == 0 && col < 2 && row < 2) 2 else 0 },
            { _, _ -> 0xB0B0B0 },
        )
        // 建物があるのは (0,0)(1,1) の 2 つ。残りは段数 0 なので箱にならない
        assertEquals(2 * 18, boxes.size / BoardMeshData.FLOATS_PER_VERTEX)
    }

    /*
    {
      "責務": { "boxColorComesFromCallback": "箱の色は buildingColorAt が返した色で決まる" },
      "処理": ["1×1 の盤面で段数 1 の箱を作り、BoardMeshData.buildBox の結果と比べる"],
      "副作用": {}
    }
    */
    @Test
    fun boxColorComesFromCallback() {
        val color = 0x3A7BD5
        val boxes = Board3DRenderer.buildBuildings(1, 1, { _, _ -> 1 }, { _, _ -> color })
        assertEquals(BoardMeshData.buildBox(0, 0, 1, color).toList(), boxes.toList())
    }

    /*
    {
      "責務": { "boxVertexCountIsFixedAndHeightGrows": "1 つの箱は段数に依らず 18 頂点で、段数が増えると高さが増える" },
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
        val low = Board3DRenderer.buildBuildings(1, 1, { _, _ -> 1 }, { _, _ -> 0xB0B0B0 })
        val high = Board3DRenderer.buildBuildings(1, 1, { _, _ -> 4 }, { _, _ -> 0xB0B0B0 })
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

    /*
    {
      "責務": { "negativeSizeIsRejected": "列数または行数が負の板・箱は IllegalArgumentException になる" },
      "処理": ["buildTiles と buildBuildings に cols = -1 を渡し、例外が出ることを確かめる"],
      "副作用": {}
    }
    */
    @Test
    fun negativeSizeIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            Board3DRenderer.buildTiles(-1, 2, { _, _ -> 0x808080 })
        }
        assertThrows(IllegalArgumentException::class.java) {
            Board3DRenderer.buildBuildings(-1, 2, { _, _ -> 1 }, { _, _ -> 0xB0B0B0 })
        }
    }

    /*
    {
      "責務": { "tileColorsContrastWithGround": "3D の区画色（用途・道路）と地面色の輝度差が 12 以上、隣り合う用途の輝度差が 8 より大きい" },
      "処理": [
        "用途の全種類（未定を含む）と道路の色を集める",
        "各色の輝度（0.299R + 0.587G + 0.114B）を求め、地面の輝度との差が 12 以上を確かめる",
        "用途同士の輝度差が 8 より大きいことを確かめる"
      ],
      "副作用": {}
    }
    */
    @Test
    fun tileColorsContrastWithGround() {
        val zoneColors = listOf(null) + ZoneUse.values().toList()
        val tileColors = zoneColors.map { Board3DRenderer.zoneColor3D(it) } + Board3DRenderer.ROAD_COLOR_3D
        val groundLuma = lumaOf(Board3DRenderer.DEFAULT_GROUND_COLOR)
        for (color in tileColors) {
            assertTrue(lumaOf(color) - groundLuma >= 12.0) { "区画色 ${color.toString(16)} と地面の輝度差が 12 未満です" }
        }
        val zoneLumas = zoneColors.map { lumaOf(Board3DRenderer.zoneColor3D(it)) }.sorted()
        for (pair in zoneLumas.zipWithNext()) {
            assertTrue(pair.second - pair.first > 8.0) { "隣り合う用途の輝度差が 8 以下です: ${pair.first} と ${pair.second}" }
        }
    }

    /*
    {
      "責務": { "buildingColorsSeparateFromTiles": "3D の建物の色が、用途の板・道路・地面と輝度で 12 以上離れ、隣り合う色とも 8 より大きく離れていることを確かめる" },
      "処理": [
        "建物の状態ごとの色と、板の色（用途・道路・地面）を集める",
        "建物の色と板の色の輝度差が 12 以上であることを確かめる",
        "建物の色どうし、板の色どうしの輝度差が、隣り合う組で 8 より大きいことを確かめる"
      ],
      "副作用": {}
    }
    */
    @Test
    fun buildingColorsSeparateFromTiles() {
        val zoneColors = listOf(null) + ZoneUse.values().toList()
        val tileColors = zoneColors.map { Board3DRenderer.zoneColor3D(it) } + Board3DRenderer.ROAD_COLOR_3D
        val buildingColors = BuildingState.values().map { Board3DRenderer.buildingColor3D(it) }
        for (building in buildingColors) {
            for (tile in tileColors) {
                assertTrue(kotlin.math.abs(lumaOf(building) - lumaOf(tile)) >= 12.0) {
                    "建物色 ${building.toString(16)} と板の色 ${tile.toString(16)} の輝度差が 12 未満です"
                }
            }
        }
        val allLumas = (buildingColors + tileColors).map { lumaOf(it) }.sorted()
        for (pair in allLumas.zipWithNext()) {
            assertTrue(pair.second - pair.first > 8.0) { "隣り合う色の輝度差が 8 以下です: ${pair.first} と ${pair.second}" }
        }
    }

    /*
    {
      "責務": { "lumaOf": "0xRRGGBB の色の輝度（0.299R + 0.587G + 0.114B、0〜255）を返す" },
      "引数": { "color": "0xRRGGBB の色" },
      "戻り値": { "luma": "輝度（0〜255）" },
      "副作用": {}
    }
    */
    private fun lumaOf(color: Int): Double {
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        return 0.299 * r + 0.587 * g + 0.114 * b
    }
}
