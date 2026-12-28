package com.tomiya.citybuilder.ui

import com.badlogic.gdx.graphics.Color
import kotlin.math.roundToInt

// 描画と同じ文字の位置（TextPlacements）から配置検査の入力を作る（AI を使わない検査）
/*
{
  "責務": {
    "ScreenLayoutAudit": "描画が使うのと同じ文字の位置から、画面の要素を配置検査の入力へ変える"
  },
  "処理": ["既定の窓の大きさと、帯の高さから、描画と同じ位置を計算する", "文字の左の余白は、文字の x と背景の左端の差で求める"],
  "補足": ["描画の処理は通らない。描画と同じ式で作った位置を検査する"]
}
*/
final class ScreenLayoutAudit {

    // 画面の要素の一覧を作る（上部バー・統計パネル・文字の帯の先頭の行）
    /*
    {
      "責務": { "boxes": "検査する画面の要素を、描画と同じ位置から作る" },
      "処理": ["窓の大きさを引数で受ける（省略時は既定の窓）", "パネルの上端と帯の高さを、描画と同じ式で求める", "各文字の位置から、余白と高さを作る"],
      "引数": { "windowWidth": "窓の幅（px）", "windowHeight": "窓の高さ（px）" },
      "戻り値": { "List<LayoutChecker.Box>": "検査の入力" },
      "副作用": { "なし": "定数を読むだけ" }
    }
    */
    fun boxes(windowWidth: Float = DEFAULT_WIDTH, windowHeight: Float = DEFAULT_HEIGHT): List<LayoutChecker.Box> {
        val width = windowWidth
        val height = windowHeight
        val text = rgb(Color.WHITE)
        val panelTop = height - CityBuilderApp.HUD_HEIGHT
        val blockHeight = CityBuilderApp.textBlockHeight(BAND_CHECKED_LINES).toFloat()
        val hud = TextPlacements.hud(height, "時刻 残高 操作").let {
            box("hud-line", it, 0f, text, rgb(CityBuilderApp.HUD_BAR))
        }
        val panelRows = (0 until PANEL_CHECKED_LINES).map { "統計 $it" }
        val panel = TextPlacements.panel(width, panelTop, panelRows).mapIndexed { index, placement ->
            box("panel-line-$index", placement, width - CityBuilderApp.PANEL_WIDTH, text, rgb(CityBuilderApp.PANEL_BACKGROUND))
        }
        val bandRows = (0 until BAND_CHECKED_LINES).map { "帯 $it" }
        val band = TextPlacements.band(blockHeight, bandRows).mapIndexed { index, placement ->
            box("band-line-$index", placement, 0f, text, BAND_BACKGROUND)
        }
        return listOf(hud) + panel + band
    }

    // 文字の位置と背景から、検査の要素を一つ作る
    /*
    {
      "責務": { "box": "一つの文字の位置と背景の左端から、検査の要素を作る" },
      "処理": ["余白は文字の x から背景の左端を引いて求める", "上端は文字の y を四捨五入する"],
      "引数": { "id": "要素の名前", "placement": "文字の位置", "backgroundLeft": "背景の左端（px）", "textRgb": "文字の色", "backgroundRgb": "背景の色" },
      "戻り値": { "LayoutChecker.Box": "検査の要素" },
      "副作用": { "なし": "計算だけを行う" }
    }
    */
    private fun box(
        id: String,
        placement: TextPlacements.TextPlacement,
        backgroundLeft: Float,
        textRgb: Triple<Int, Int, Int>,
        backgroundRgb: Triple<Int, Int, Int>,
    ): LayoutChecker.Box = LayoutChecker.Box(
        id = id, kind = "text", row = null, top = placement.y.roundToInt(),
        padding = (placement.x - backgroundLeft).roundToInt(), fontSize = JapaneseFontLoader.FONT_SIZE,
        textRgb = textRgb, backgroundRgb = backgroundRgb,
    )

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
        // 既定の窓の大きさ（GraphicsSettings の既定値と同じ）
        val DEFAULT_WIDTH = GraphicsSettings().width.toFloat()
        val DEFAULT_HEIGHT = GraphicsSettings().height.toFloat()
        // 統計パネルの先頭から検査する行数
        const val PANEL_CHECKED_LINES = 3
        // 文字の帯の先頭から検査する行数
        const val BAND_CHECKED_LINES = 3
        // 文字の帯の背景（黒）
        val BAND_BACKGROUND = Triple(0, 0, 0)
    }
}
