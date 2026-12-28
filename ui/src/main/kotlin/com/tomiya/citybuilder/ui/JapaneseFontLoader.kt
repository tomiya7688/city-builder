package com.tomiya.citybuilder.ui

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator.FreeTypeFontParameter

/*
{
  "責務": { "JapaneseFontLoader": "同梱の日本語フォント（Noto Sans JP、SIL OFL 1.1）から、画面に描く BitmapFont を作る" },
  "フィールド": {
    "fontPath": "classpath 上のフォントの場所（ui の resources に同梱）",
    "fontSize": "文字の大きさ（ピクセル）"
  },
  "処理": [
    "ASCII・かな・CJK 統合漢字の文字の並びを作る",
    "フォントから必要な文字の画像を生成し、BitmapFont にする"
  ],
  "副作用": { "GPU": "文字の画像（テクスチャ）を作る。呼び出し側が dispose する" },
  "補足": [
    "ライセンス文は resources/fonts/LICENSE-NotoSansJP.txt に同梱する",
    "描画の色や配置は持たない（画面の描画の側が決める）"
  ]
}
*/
final class JapaneseFontLoader {

    /*
    {
      "責務": { "load": "同梱フォントから BitmapFont を作る" },
      "処理": ["フォントの生成器を開く", "文字の並びを指定して生成する", "生成器を閉じる"],
      "戻り値": { "font": "描画に使う BitmapFont（呼び出し側が dispose する）" },
      "副作用": { "Gdx.files": "classpath のフォントを読む" },
      "エラー": { "GdxRuntimeException": "フォントが無い、読めない場合" }
    }
    */
    fun load(fontSize: Int = FONT_SIZE): BitmapFont {
        val generator = FreeTypeFontGenerator(Gdx.files.classpath(FONT_PATH))
        try {
            val parameter = FreeTypeFontParameter().apply {
                size = fontSize
                characters = glyphCharacters()
            }
            return generator.generateFont(parameter)
        } finally {
            generator.dispose()
        }
    }

    /*
    {
      "責務": { "glyphCharacters": "生成する文字の並びを返す（ASCII・かな・CJK 統合漢字）" },
      "処理": ["ASCII の表示できる文字を並べる", "かな・記号（U+3000〜U+30FF）を並べる", "CJK 統合漢字（U+4E00〜U+9FFF）を並べる", "全角・半角形（U+FF00〜U+FFEF）を並べる"],
      "戻り値": { "characters": "文字の並び（重複なし）" }
    }
    */
    fun glyphCharacters(): String {
        val builder = StringBuilder()
        for (code in 0x20..0x7E) builder.append(code.toChar())
        for (code in 0x3000..0x30FF) builder.append(code.toChar())
        for (code in 0x4E00..0x9FFF) builder.append(code.toChar())
        for (code in 0xFF00..0xFFEF) builder.append(code.toChar())
        return builder.toString()
    }

    internal companion object {
        // 同梱フォントの場所（ui の resources 配下）
        const val FONT_PATH = "fonts/NotoSansJP-Regular.ttf"
        // 画面に描く文字の大きさ（ピクセル）
        const val FONT_SIZE = 22
    }
}
