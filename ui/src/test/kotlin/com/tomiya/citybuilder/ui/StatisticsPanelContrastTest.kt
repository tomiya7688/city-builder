package com.tomiya.citybuilder.ui

import com.badlogic.gdx.graphics.Color
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.pow

/*
{
  "責務": { "StatisticsPanelContrastTest": "統計パネルの本文の文字色と背景色 PANEL_BACKGROUND の対比比率が WCAG AA（4.5:1 以上）であることを確かめる" }
}
*/
final class StatisticsPanelContrastTest {
    /*
    {
      "責務": { "panelTextContrastMeetsWcagAa": "統計パネルの本文の文字色と背景色の対比比率が 4.5:1 以上である" },
      "処理": [
        "文字色（Color.WHITE、描画の既定の色）と背景色 PANEL_BACKGROUND の相対輝度を WCAG の式で求める",
        "明るい方と暗い方の輝度から対比比率を求め、4.5 以上であることを確かめる"
      ],
      "副作用": {}
    }
    */
    @Test
    fun panelTextContrastMeetsWcagAa() {
        val text = Color.WHITE
        val background = CityBuilderApp.PANEL_BACKGROUND
        val ratio = contrastRatio(relativeLuminance(text), relativeLuminance(background))
        assertTrue(ratio >= WCAG_AA_MIN_RATIO, "統計パネルの対比比率が 4.5:1 未満: $ratio")
    }

    /*
    {
      "責務": { "whiteOnPanelBackgroundRatioIsStable": "白と PANEL_BACKGROUND の対比比率が期待値に一致する（計算式の検査）" },
      "処理": [
        "白の相対輝度が 1.0 であることを確かめる",
        "PANEL_BACKGROUND の相対輝度から対比比率を求め、期待値 13.6 前後（許容差 0.1）と比べる"
      ],
      "副作用": {}
    }
    */
    @Test
    fun whiteOnPanelBackgroundRatioIsStable() {
        assertEquals(1.0, relativeLuminance(Color.WHITE), 1e-9)
        val background = CityBuilderApp.PANEL_BACKGROUND
        val ratio = contrastRatio(relativeLuminance(Color.WHITE), relativeLuminance(background))
        assertEquals(13.6, ratio, 0.1, "白と PANEL_BACKGROUND の対比比率")
    }

    /*
    {
      "責務": { "relativeLuminance": "sRGB の色の相対輝度（WCAG の式）を求める" },
      "処理": [
        "各成分を 0〜1 に直し、sRGB の式で線形化する（0.03928 以下は 12.92 で割る）",
        "0.2126R + 0.7152G + 0.0722B を返す"
      ],
      "引数": { "color": "輝度を求める色（不透明の sRGB）" },
      "戻り値": { "Double": "相対輝度（0.0〜1.0）" },
      "副作用": {}
    }
    */
    private fun relativeLuminance(color: Color): Double {
        val r = linearize(color.r.toDouble())
        val g = linearize(color.g.toDouble())
        val b = linearize(color.b.toDouble())
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /*
    {
      "責務": { "linearize": "sRGB の一成分を線形の値に直す" },
      "処理": ["0.03928 以下は 12.92 で割り、それより大きい値は (c + 0.055) / 1.055 の 2.4 乗にする"],
      "引数": { "channel": "sRGB の一成分（0.0〜1.0）" },
      "戻り値": { "Double": "線形化した一成分（0.0〜1.0）" },
      "副作用": {}
    }
    */
    private fun linearize(channel: Double): Double =
        if (channel <= SRGB_THRESHOLD) channel / 12.92
        else ((channel + 0.055) / 1.055).pow(2.4)

    /*
    {
      "責務": { "contrastRatio": "二つの相対輝度から WCAG の対比比率を求める" },
      "処理": ["明るい方の輝度に 0.05 を足したものを、暗い方の輝度に 0.05 を足したもので割る"],
      "引数": { "first": "一方の相対輝度", "second": "もう一方の相対輝度" },
      "戻り値": { "Double": "対比比率（1.0〜21.0）" },
      "副作用": {}
    }
    */
    private fun contrastRatio(first: Double, second: Double): Double {
        val lighter = maxOf(first, second)
        val darker = minOf(first, second)
        return (lighter + 0.05) / (darker + 0.05)
    }

    companion object {
        // WCAG AA の本文の最小対比比率（この試験の閾値。下げてはいけない）
        private const val WCAG_AA_MIN_RATIO = 4.5
        // sRGB の線形化の境界値（WCAG の式）
        private const val SRGB_THRESHOLD = 0.03928
    }
}
