package com.tomiya.citybuilder.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

/*
{
  "責務": { "BoardGeometryTest": "格子の配置が範囲に収まり、中央に置かれ、セルの位置が正しいことを確かめる" }
}
*/
final class BoardGeometryTest {
    /*
    {
      "責務": { "fitsByLimitingDimension": "幅と高さのうち厳しい方でセルの一辺を決める" }
    }
    */
    @Test
    fun fitsByLimitingDimension() {
        // 幅 640 / 64 = 10、高さ 300 / 48 = 6.25 → 一辺は 6
        val geometry = BoardFit.fit(64, 48, 0f, 0f, 640f, 300f)
        assertEquals(6f, geometry.cell)
        assertEquals(64, geometry.gridWidth)
    }

    /*
    {
      "責務": { "centersGridInArea": "格子は範囲の中央に置かれる" }
    }
    */
    @Test
    fun centersGridInArea() {
        val geometry = BoardFit.fit(10, 10, 0f, 0f, 200f, 120f)
        // 一辺は 12。格子の幅は 120。範囲の幅 200 の中央なので左は 40
        assertEquals(12f, geometry.cell)
        assertEquals(40f, geometry.originX)
        assertEquals(0f, geometry.originY)
    }

    /*
    {
      "責務": { "cellPositionsFromOrigin": "セルの左と下は、原点からの位置で求まる" }
    }
    */
    @Test
    fun cellPositionsFromOrigin() {
        val geometry = BoardGeometry(cell = 4f, originX = 10f, originY = 20f, gridWidth = 5, gridHeight = 5)
        assertEquals(18f, geometry.cellLeft(2))
        assertEquals(40f, geometry.cellBottom(5))
    }

    /*
    {
      "責務": { "keepsOnePixelWhenAreaIsTooSmall": "範囲が小さすぎても一辺は 1 ピクセルを保つ" }
    }
    */
    @Test
    fun keepsOnePixelWhenAreaIsTooSmall() {
        val geometry = BoardFit.fit(100, 100, 0f, 0f, 10f, 10f)
        assertEquals(1f, geometry.cell)
    }

    /*
    {
      "責務": { "rejectsEmptyGrid": "格子が空なら拒否する" }
    }
    */
    @Test
    fun rejectsEmptyGrid() {
        assertThrows(IllegalArgumentException::class.java) { BoardFit.fit(0, 5, 0f, 0f, 10f, 10f) }
    }
}
