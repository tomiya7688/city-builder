package com.tomiya.citybuilder.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/*
{
  "責務": { "BoardPointerTest": "画面の点が正しいセルに対応し、盤面の外は null になることを確かめる" }
}
*/
final class BoardPointerTest {
    private val geometry = BoardGeometry(cell = 10f, originX = 100f, originY = 50f, gridWidth = 5, gridHeight = 4)

    /*
    {
      "責務": { "pointInsideCellMapsToIt": "セルの内側の点は、そのセルになる" }
    }
    */
    @Test
    fun pointInsideCellMapsToIt() {
        assertEquals(BoardCell(2, 3), BoardPointer.cellAt(geometry, 125f, 85f))
    }

    /*
    {
      "責務": { "pointOutsideGridIsNull": "盤面の外の点は null" }
    }
    */
    @Test
    fun pointOutsideGridIsNull() {
        assertNull(BoardPointer.cellAt(geometry, 99f, 60f))
        assertNull(BoardPointer.cellAt(geometry, 150f, 90f))
    }
}
