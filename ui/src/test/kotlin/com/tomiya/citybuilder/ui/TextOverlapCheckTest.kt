package com.tomiya.citybuilder.ui

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 文字の帯と盤面が重ならず、文字が帯の中に収まることを確かめる（AI を使わない検査）
/*
{
  "責務": {
    "TextOverlapCheckTest": "文字の帯と盤面が重ならず、文字が帯の中に収まることを確かめる（AI を使わない）"
  }
}
*/
final class TextOverlapCheckTest {

    // どの行数でも、最後の行の下端が帯の下端より上にあり、帯が文字を覆うことを確かめる
    /*
    {
      "責務": {
        "everyLineCountFitsInsideTheBand": "どの行数でも、最後の行の下端が帯の中に収まることを確かめる"
      }
    }
    */
    @Test
    fun everyLineCountFitsInsideTheBand() {
        for (lines in 1..ScreenTextFrame.MAX_LINES) {
            val band = CityBuilderApp.textBlockHeight(lines)
            // 最後の行の基準線（上からの距離）と、文字の下のはみ出し（下に伸びる分）
            val lastBaseline = CityBuilderApp.TOP_MARGIN + CityBuilderApp.LINE_GAP * (lines - 1)
            val bottomOfText = lastBaseline + FONT_DESCENT_PX
            assertTrue(
                band >= bottomOfText,
                "行数 $lines で、文字の下端（$bottomOfText）が帯（$band）からはみ出します",
            )
        }
    }

    // 帯は、行数が増えるほど高くなり、盤面を押し潰さない上限の中に収まることを確かめる
    /*
    {
      "責務": {
        "bandGrowsWithLinesAndStaysWithinTheWindow": "帯は行数とともに高くなり、窓の半分に収まることを確かめる"
      }
    }
    */
    @Test
    fun bandGrowsWithLinesAndStaysWithinTheWindow() {
        val window = GraphicsSettings().height.toFloat()
        var previous = 0f
        for (lines in 1..CityBuilderApp.MAX_BAND_LINES) {
            val band = CityBuilderApp.textBlockHeight(lines)
            assertTrue(band > previous, "行数 $lines で帯が高くなりません")
            assertTrue(band < window / 2, "行数 $lines で帯が窓の半分を超えます: $band")
            previous = band
        }
    }

    private companion object {
        // 文字の大きさ 22px のフォントで、基準線より下にはみ出す量の上限（仮の値。フォントの計測で確かめ直す）
        const val FONT_DESCENT_PX = 24f
    }
}
