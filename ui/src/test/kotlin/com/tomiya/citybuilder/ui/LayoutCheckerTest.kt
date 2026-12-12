package com.tomiya.citybuilder.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 配置の小さな欠点を、座標と色の値だけで見つけられることを確かめる（AI を使わない検査）
/*
{
  "責務": {
    "LayoutCheckerTest": "良い配置では欠点が無く、各欠点が対応する規則で見つかることを確かめる"
  }
}
*/
final class LayoutCheckerTest {

    private val checker = LayoutChecker()
    private val white = Triple(255, 255, 255)
    private val black = Triple(0, 0, 0)
    private val grey = Triple(120, 120, 120)

    // 良い配置の要素（白地に黒の文字、余白 16px、同じ行・同じ大きさ）
    /*
    {
      "責務": { "good": "欠点の無い要素を作る" },
      "引数": { "id": "要素の名前", "row": "行の番号", "top": "上端", "size": "文字の大きさ" },
      "戻り値": { "LayoutChecker.Box": "良い要素" }
    }
    */
    private fun good(id: String, row: Int? = 1, top: Int = 100, size: Int = 18) = LayoutChecker.Box(
        id = id, kind = "card", row = row, top = top, padding = 16, fontSize = size,
        textRgb = black, backgroundRgb = white,
    )

    // 良い配置には欠点が無いことを確かめる
    /*
    {
      "責務": { "goodLayoutHasNoViolation": "欠点の無い配置が一つも指摘されないことを確かめる" }
    }
    */
    @Test
    fun goodLayoutHasNoViolation() {
        assertEquals(emptyList<LayoutChecker.Violation>(), checker.check(listOf(good("a"), good("b", top = 101))))
    }

    // 弱いコントラストを見つけることを確かめる
    /*
    {
      "責務": { "weakContrastIsFound": "文字と背景の色が近いと、contrast の規則で見つかることを確かめる" }
    }
    */
    @Test
    fun weakContrastIsFound() {
        val box = good("a").copy(textRgb = grey, backgroundRgb = Triple(130, 130, 130))
        val rules = checker.check(listOf(box)).map { it.rule }
        assertTrue(rules.contains("contrast"), "contrast が見つかりません: $rules")
    }

    // 行のずれを見つけることを確かめる（許容差を超えたずれだけを指摘する）
    /*
    {
      "責務": { "rowOffsetIsFoundOnlyBeyondTolerance": "同じ行で許容差を超えたずれだけが row-offset になることを確かめる" }
    }
    */
    @Test
    fun rowOffsetIsFoundOnlyBeyondTolerance() {
        val shifted = checker.check(listOf(good("a"), good("b", top = 112))).map { it.rule }
        assertEquals(listOf("row-offset"), shifted)
        val within = checker.check(listOf(good("a"), good("b", top = 102)))
        assertEquals(emptyList<LayoutChecker.Violation>(), within)
    }

    // 余白の欠如を見つけることを確かめる
    /*
    {
      "責務": { "missingPaddingIsFound": "余白が下限未満だと padding の規則で見つかることを確かめる" }
    }
    */
    @Test
    fun missingPaddingIsFound() {
        val box = good("a").copy(padding = 0)
        val rules = checker.check(listOf(box)).map { it.rule }
        assertTrue(rules.contains("padding"), "padding が見つかりません: $rules")
    }

    // 同じ種類の文字の大きさの不揃いを見つけることを確かめる
    /*
    {
      "責務": { "fontSizeMismatchIsFound": "同じ種類で文字の大きさが違うと font-size の規則で見つかることを確かめる" }
    }
    */
    @Test
    fun fontSizeMismatchIsFound() {
        val rules = checker.check(listOf(good("a"), good("b", size = 26))).map { it.rule }
        assertTrue(rules.contains("font-size"), "font-size が見つかりません: $rules")
    }

    // WCAG のコントラスト比の既知の値（白と黒は 21）を確かめる
    /*
    {
      "責務": { "blackOnWhiteIsTwentyOne": "白と黒のコントラスト比が 21 になることを確かめる" }
    }
    */
    @Test
    fun blackOnWhiteIsTwentyOne() {
        assertEquals(21.0, checker.contrastRatio(black, white), 0.01)
    }
}
