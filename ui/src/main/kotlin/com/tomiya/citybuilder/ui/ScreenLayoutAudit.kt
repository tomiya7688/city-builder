package com.tomiya.citybuilder.ui

import com.badlogic.gdx.graphics.Color

// 実際の画面の定数（余白・色・文字の大きさ）から、配置検査の入力を作る（AI を使わない検査）
/*
{
  "責務": {
    "ScreenLayoutAudit": "描画で使う定数から、画面の要素を配置検査の入力へ変える"
  },
  "処理": ["上部バーの一行と、統計パネルの行を要素にする", "色は描画で使う Color を 0 から 255 の値に直す"],
  "補足": ["描画の処理は通らない。定数の値だけを検査する"]
}
*/
final class ScreenLayoutAudit {

    // 画面の要素の一覧を作る（上部バーの一行と、統計パネルの行）
    /*
    {
      "責務": { "boxes": "検査する画面の要素を、描画の定数から作る" },
      "処理": ["上部バーの文字を一つ作る", "統計パネルの先頭の三行を作る"],
      "戻り値": { "List<LayoutChecker.Box>": "検査の入力" },
      "副作用": { "なし": "定数を読むだけ" }
    }
    */
    fun boxes(): List<LayoutChecker.Box> {
        val text = rgb(Color.WHITE)
        val hud = LayoutChecker.Box(
            id = "hud-line", kind = "text", row = null, top = 0,
            padding = CityBuilderApp.LEFT.toInt(), fontSize = JapaneseFontLoader.FONT_SIZE,
            textRgb = text, backgroundRgb = rgb(CityBuilderApp.HUD_BAR),
        )
        val panel = (0 until PANEL_CHECKED_LINES).map { index ->
            LayoutChecker.Box(
                id = "panel-line-$index", kind = "text", row = null,
                top = (CityBuilderApp.TOP_MARGIN + CityBuilderApp.LINE_GAP * index).toInt(),
                padding = CityBuilderApp.PANEL_PADDING.toInt(), fontSize = JapaneseFontLoader.FONT_SIZE,
                textRgb = text, backgroundRgb = rgb(CityBuilderApp.PANEL_BACKGROUND),
            )
        }
        // 下端の文字の帯は、描画の背景（黒）の上に半透明の黒を重ねるので、実際の背景は黒になる
        val band = (0 until PANEL_CHECKED_LINES).map { index ->
            LayoutChecker.Box(
                id = "band-line-$index", kind = "text", row = null,
                top = (CityBuilderApp.LINE_GAP * index).toInt(),
                padding = CityBuilderApp.LEFT.toInt(), fontSize = JapaneseFontLoader.FONT_SIZE,
                textRgb = text, backgroundRgb = BAND_BACKGROUND,
            )
        }
        return listOf(hud) + panel + band
    }

    // Color を 0 から 255 の三つ組に直す
    /*
    {
      "責務": { "rgb": "描画の色を、検査が使う 0 から 255 の値へ直す" },
      "引数": { "color": "描画の色（0 から 1）" },
      "戻り値": { "Triple<Int, Int, Int>": "0 から 255 の三つ組" },
      "副作用": { "なし": "計算だけを行う" }
    }
    */
    private fun rgb(color: Color): Triple<Int, Int, Int> =
        Triple((color.r * 255).toInt(), (color.g * 255).toInt(), (color.b * 255).toInt())

    private companion object {
        // 文字の帯の背景（黒）
        val BAND_BACKGROUND = Triple(0, 0, 0)
        // 統計パネルの先頭から検査する行数（描画の上限と同じ考え方で、三行を代表にする）
        const val PANEL_CHECKED_LINES = 3
    }
}
