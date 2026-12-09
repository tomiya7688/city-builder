package com.tomiya.citybuilder.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/*
{
  "責務": { "PlotDragTest": "マウスの範囲が区画の一行に正しく直り、盤面の外や未操作は扱わないことを確かめる" }
}
*/
final class PlotDragTest {
    /*
    {
      "責務": { "normalizesDragFromAnyCorner": "どの向きに囲んでも、左下と右上の順の一行になる" }
    }
    */
    @Test
    fun normalizesDragFromAnyCorner() {
        val drag = PlotDrag()
        drag.begin(BoardCell(5, 4))
        drag.drag(BoardCell(2, 1))
        assertEquals("区画 3 2 1 5 4", drag.finish(3L))
    }

    /*
    {
      "責務": { "singleClickMakesOneCellPlot": "押して離しただけなら一つのセルの区画になる" }
    }
    */
    @Test
    fun singleClickMakesOneCellPlot() {
        val drag = PlotDrag()
        drag.begin(BoardCell(7, 0))
        assertEquals("区画 1 7 0 7 0", drag.finish(1L))
    }

    /*
    {
      "責務": { "finishWithoutPressIsNull": "押していない時に離しても何も作らない" }
    }
    */
    @Test
    fun finishWithoutPressIsNull() {
        assertNull(PlotDrag().finish(1L))
    }

    /*
    {
      "責務": { "finishClearsRecord": "離した後は記録が消え、二回目の離しは何も作らない" }
    }
    */
    @Test
    fun finishClearsRecord() {
        val drag = PlotDrag()
        drag.begin(BoardCell(1, 1))
        drag.finish(1L)
        assertNull(drag.finish(1L))
    }
}
