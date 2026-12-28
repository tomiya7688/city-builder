package com.tomiya.citybuilder.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// 画面の行から UIA の要素の一覧を作る処理の並び・空行の扱い・役割を確かめるテスト
/*
{
  "責務": {
    "UiaElementCatalogTest": "上部バー・統計パネル・文字の帯・入力欄の要素の並びと役割を確かめる"
  }
}
*/
final class UiaElementCatalogTest {

    /*
    {
      "責務": {
        "ordersHudPanelBandInput": "要素の並びが、上部バー→パネル→帯→入力欄の順になることを確かめる"
      }
    }
    */
    @Test
    fun `要素の並びは上部バー、パネル、帯、入力欄の順`() {
        val elements = UiaElementCatalog().elements(
            hudLine = "HUD",
            panelLines = listOf("P1", "P2"),
            bandLines = listOf("B1", "B2"),
            inputLine = "入力",
        )
        assertEquals(
            listOf(
                UiaElement("text", "HUD"),
                UiaElement("text", "P1"),
                UiaElement("text", "P2"),
                UiaElement("text", "B1"),
                UiaElement("text", "B2"),
                UiaElement("edit", "入力欄"),
            ),
            elements,
        )
    }

    /*
    {
      "責務": {
        "skipsBlankLines": "空の行（空白だけを含む行も）が要素にならないことを確かめる"
      }
    }
    */
    @Test
    fun `空の行は要素にしないが、入力欄は空でも出す`() {
        val elements = UiaElementCatalog().elements(
            hudLine = "",
            panelLines = listOf("", "  ", "P"),
            bandLines = listOf("B", ""),
            inputLine = "",
        )
        assertEquals(
            listOf(UiaElement("text", "P"), UiaElement("text", "B"), UiaElement("edit", "入力欄")),
            elements,
        )
    }

    /*
    {
      "責務": {
        "inputIsEditWithFixedName": "入力欄の役割が edit で、名前が \"入力欄\" になり、入力中の文字を名前に入れないことを確かめる"
      }
    }
    */
    @Test
    fun `入力欄は role が edit で name が 入力欄`() {
        val elements = UiaElementCatalog().elements("", emptyList(), emptyList(), "> 道路 0 0")
        assertEquals(listOf(UiaElement("edit", "入力欄")), elements)
    }

    /*
    {
      "責務": {
        "assignsGeometryInOrder": "位置を渡すと要素の順番どおりに矩形が付き、足りない分は 0、余った矩形は無視されることを確かめる"
      }
    }
    */
    @Test
    fun `位置を渡すと要素の順番どおりに矩形を付ける`() {
        val elements = UiaElementCatalog().elements(
            hudLine = "HUD",
            panelLines = listOf("P"),
            bandLines = listOf("B"),
            inputLine = "入力",
            geometry = listOf(
                UiaRect(1, 2, 3, 4),
                UiaRect(5, 6, 7, 8),
                UiaRect(9, 10, 11, 12),
                UiaRect(13, 14, 15, 16),
                UiaRect(99, 99, 99, 99),
            ),
        )
        assertEquals(
            listOf(
                UiaElement("text", "HUD", 1, 2, 3, 4),
                UiaElement("text", "P", 5, 6, 7, 8),
                UiaElement("text", "B", 9, 10, 11, 12),
                UiaElement("edit", "入力欄", 13, 14, 15, 16),
            ),
            elements,
        )
        // 矩形が足りない時は、その要素の位置は 0 のまま
        val short = UiaElementCatalog().elements("H", emptyList(), emptyList(), "", geometry = emptyList())
        assertEquals(listOf(UiaElement("text", "H"), UiaElement("edit", "入力欄")), short)
    }

    /*
    {
      "責務": {
        "bandAndPanelAreText": "文字の帯と統計パネルの行の役割が text になることを確かめる"
      }
    }
    */
    @Test
    fun `文字の行の role は text`() {
        val elements = UiaElementCatalog().elements("H", listOf("P"), listOf("B"), "")
        assertEquals(listOf("text", "text", "text", "edit"), elements.map { it.role })
        assertEquals(UiaElementCatalog.ROLE_TEXT, elements[1].role)
    }

    /*
    {
      "責務": {
        "cameraStateIsTextWithValues": "視点の状態の要素が text になり、向き・傾き・距離の値を文字に含むことを確かめる"
      }
    }
    */
    @Test
    fun `視点の状態は text の要素で 向き・傾き・距離の値を含む`() {
        val element = UiaElementCatalog().cameraStateElement(yawDegrees = 45, tiltDegrees = 30, distance = 7.5)
        assertEquals(UiaElement("text", "視点 向き 45度 傾き 30度 距離 7.5"), element)
        assertEquals(0, element.x)
        assertEquals(0, element.height)
    }

    /*
    {
      "責務": {
        "elementsIncludesCameraState": "elements() に視点の状態を渡すと、帯の後・入力欄の前に視点の要素が並ぶことを確かめる"
      }
    }
    */
    @Test
    fun `elements は視点の状態を帯の後・入力欄の前に含める`() {
        val elements = UiaElementCatalog().elements(
            hudLine = "HUD",
            panelLines = listOf("P"),
            bandLines = listOf("B"),
            inputLine = "入力",
            camera = UiaCamera(yawDegrees = 45, tiltDegrees = 30, distance = 7.5),
        )
        assertEquals(
            listOf(
                UiaElement("text", "HUD"),
                UiaElement("text", "P"),
                UiaElement("text", "B"),
                UiaElement("text", "視点 向き 45度 傾き 30度 距離 7.5"),
                UiaElement("edit", "入力欄"),
            ),
            elements,
        )
    }
}
