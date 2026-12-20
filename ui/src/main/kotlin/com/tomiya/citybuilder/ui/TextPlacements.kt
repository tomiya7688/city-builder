package com.tomiya.citybuilder.ui

// 画面の文字の位置を計算する（描画と配置検査が同じ式を使うための一か所）
/*
{
  "責務": {
    "TextPlacements": "上部バー・統計パネル・文字の帯の文字の位置を、描画と検査で同じ式から作る"
  },
  "補足": ["描画は、ここで作った位置にそのまま描く", "配置検査は、ここで作った位置から余白を求める"]
}
*/
object TextPlacements {

    // 文字の一つの位置（描く文字と、基準点の x と y）
    /*
    {
      "責務": { "TextPlacement": "一行の文字と、その描く位置を表す" },
      "フィールド": { "text": "描く文字", "x": "左端の x（px）", "y": "基準の y（px、画面の下から）" }
    }
    */
    final data class TextPlacement(val text: String, val x: Float, val y: Float)

    // 文字の上端の画面の y（画面の上が原点）を、描画の位置から求める
    /*
    {
      "責務": { "screenTop": "描画の y（画面の下が原点・文字の上端）を、UIA の上端の y（画面の上が原点）に直す" },
      "処理": ["窓の高さから描画の y を引く", "libGDX の BitmapFont は y を文字の上端として描くため、基線の補正をしない"],
      "引数": { "windowHeight": "窓の高さ（px）", "placement": "描画の位置" },
      "戻り値": "上端の y（px、画面の上が原点）",
      "副作用": { "なし": "計算だけを行う" },
      "補足": ["矩形の上端と描画の文字の上端を一致させるための式", "以前は文字の高さを引いていたため、矩形が文字より上にずれていた"]
    }
    */
    fun screenTop(windowHeight: Float, placement: TextPlacement): Float = windowHeight - placement.y

    // 上部バーの一行の位置を返す
    /*
    {
      "責務": { "hud": "上部バーの一行の位置を作る" },
      "引数": { "windowTop": "窓の上端の y（px）", "text": "一行の文字" },
      "戻り値": { "TextPlacement": "上部バーの文字の位置" },
      "副作用": { "なし": "計算だけを行う" }
    }
    */
    fun hud(windowTop: Float, text: String): TextPlacement =
        TextPlacement(text, CityBuilderApp.LEFT, windowTop - HUD_BASELINE_OFFSET_PX)

    // 統計パネルの行の位置を、上から順に返す
    /*
    {
      "責務": { "panel": "統計パネルの各行の位置を作る" },
      "処理": ["左端から余白の分だけ内側に置く", "行ごとに LINE_GAP ずつ下へ並べる"],
      "引数": { "windowWidth": "窓の幅（px）", "panelTop": "パネルの上端の y（px）", "rows": "描く行" },
      "戻り値": { "List<TextPlacement>": "各行の位置" },
      "副作用": { "なし": "計算だけを行う" }
    }
    */
    fun panel(windowWidth: Float, panelTop: Float, rows: List<String>): List<TextPlacement> {
        val left = windowWidth - CityBuilderApp.PANEL_WIDTH
        return rows.mapIndexed { index, text ->
            TextPlacement(text, left + CityBuilderApp.PANEL_PADDING, panelTop - CityBuilderApp.TOP_MARGIN - CityBuilderApp.LINE_GAP * index)
        }
    }

    // 下端の文字の帯の行の位置を、上から順に返す
    /*
    {
      "責務": { "band": "下端の文字の帯の各行の位置を作る" },
      "処理": ["入力欄の上端から一行目を置く", "行ごとに LINE_GAP ずつ上へ並べる"],
      "引数": { "blockHeight": "帯の高さ（px）", "lines": "描く行" },
      "戻り値": { "List<TextPlacement>": "各行の位置" },
      "副作用": { "なし": "計算だけを行う" }
    }
    */
    fun band(blockHeight: Float, lines: List<String>): List<TextPlacement> {
        val top = blockHeight - CityBuilderApp.TOP_MARGIN
        return lines.mapIndexed { index, text -> TextPlacement(text, CityBuilderApp.LEFT, top - CityBuilderApp.LINE_GAP * index) }
    }

    // 上部バーの文字の基準線を、窓の上端から下へずらす量（px）
    /*
    {
      "責務": { "HUD_BASELINE_OFFSET_PX": "上部バーの文字の基準線の位置（窓の上端からの距離）" }
    }
    */
    const val HUD_BASELINE_OFFSET_PX = 11f
}
