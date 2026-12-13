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
    fun `空の行は要素にしない`() {
        val elements = UiaElementCatalog().elements(
            hudLine = "",
            panelLines = listOf("", "  ", "P"),
            bandLines = listOf("B", ""),
            inputLine = "",
        )
        assertEquals(listOf(UiaElement("text", "P"), UiaElement("text", "B")), elements)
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
        "bandAndPanelAreText": "文字の帯と統計パネルの行の役割が text になることを確かめる"
      }
    }
    */
    @Test
    fun `文字の行の role は text`() {
        val elements = UiaElementCatalog().elements("H", listOf("P"), listOf("B"), "")
        assertEquals(listOf("text", "text", "text"), elements.map { it.role })
        assertEquals(UiaElementCatalog.ROLE_TEXT, elements[1].role)
    }
}
