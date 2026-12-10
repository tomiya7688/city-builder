package com.tomiya.citybuilder.ui

import com.badlogic.gdx.graphics.Color
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 画面の見やすさを、描画の定数から計算して確かめる（AI を使わない検査）
/*
{
  "責務": {
    "GuiLayoutCheckTest": "文字の色の比と、文字の幅が窓に収まることを計算で確かめる（AI を使わない）"
  }
}
*/
final class GuiLayoutCheckTest {

    // 文字（白）が、帯の色を重ねた背景の上で、WCAG の 4.5:1 以上のコントラストを持つことを確かめる
    /*
    {
      "責務": {
        "textContrastOverBandMeetsWcagAa": "帯を重ねた背景の上の白い文字が、WCAG AA（4.5:1）を満たすことを確かめる"
      }
    }
    */
    @Test
    fun textContrastOverBandMeetsWcagAa() {
        val background = composite(CityBuilderApp.BACKDROP, CityBoardRenderer.GROUND)
        val ratio = contrastRatio(Color.WHITE, background)
        assertTrue(ratio >= WCAG_AA_RATIO, "コントラスト比が足りません: %.2f".format(ratio))
    }

    // 最も幅の広い文字（全角で、列数の上限いっぱい）でも、既定の窓の幅に収まることを確かめる
    /*
    {
      "責務": {
        "widestTextLineFitsTheDefaultWindow": "列数の上限いっぱいの文字が、既定の窓の幅に収まることを確かめる"
      }
    }
    */
    @Test
    fun widestTextLineFitsTheDefaultWindow() {
        val graphics = GraphicsSettings()
        val longInput = "道路 ".repeat(40)
        val lines = ScreenTextFrame.lines("時刻 ${"9".repeat(40)}", longInput, "あ".repeat(200))
        lines.forEach { line ->
            assertTrue(line.codePointCount(0, line.length) <= ScreenTextFrame.COLUMNS, "列数を超えています: $line")
        }
        // 一列を最大の文字幅（文字の大きさと同じ）で数えても、左の余白を入れて窓に収まる
        val widest = ScreenTextFrame.COLUMNS * graphics.fontSize + CityBuilderApp.LEFT
        assertTrue(widest <= graphics.width, "文字が窓の幅を超えます: $widest > ${graphics.width}")
    }

    // 背景の帯を、半透明の黒として黒い地面の上に重ねた色を求める
    private fun composite(top: Color, bottom: Color): Color = Color(
        bottom.r * (1f - top.a) + top.r * top.a,
        bottom.g * (1f - top.a) + top.g * top.a,
        bottom.b * (1f - top.a) + top.b * top.a,
        1f,
    )

    // WCAG の相対輝度から、二つの色のコントラスト比を求める
    private fun contrastRatio(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    // WCAG の定義どおり、ガンマを外した相対輝度を求める
    private fun luminance(c: Color): Double {
        fun channel(v: Float): Double {
            val x = v.toDouble()
            return if (x <= 0.03928) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(c.r) + 0.7152 * channel(c.g) + 0.0722 * channel(c.b)
    }

    private companion object {
        // 通常の文字に求められる最低のコントラスト比（WCAG 2.1 の AA）
        const val WCAG_AA_RATIO = 4.5
    }
}
