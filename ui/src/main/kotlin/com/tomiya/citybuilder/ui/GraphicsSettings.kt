package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.SettingsText

/*
{
  "責務": { "RenderQuality": "描画の細かさの 3 段階（low・medium・high）を持つ" },
  "フィールド": {
    "fileValue": "設定ファイルに書く値（low・medium・high）",
    "label": "表示の日本語名（低・中・高）",
    "samples": "窓の多重サンプリング（アンチエイリアス）の数（low は 0、medium は 2、high は 4）"
  },
  "補足": ["既定は MEDIUM", "設定ファイルの値が不正な時は既定（MEDIUM）に戻す", "samples は起動時の窓の設定に使い、次の起動から効く"]
}
*/
enum class RenderQuality(val fileValue: String, val label: String, val samples: Int) {
    // 低: 多重サンプリングを使わない
    LOW("low", "低", 0),
    // 中: 多重サンプリングを 2 にする（既定）
    MEDIUM("medium", "中", 2),
    // 高: 多重サンプリングを 4 にする
    HIGH("high", "高", 4);

    companion object {
        /*
        {
          "責務": { "fromFileValue": "設定ファイルの値から描画の細かさを探す" },
          "引数": { "text": "設定ファイルの値" },
          "戻り値": "描画の細かさ。該当が無ければ null"
        }
        */
        fun fromFileValue(text: String): RenderQuality? = values().firstOrNull { it.fileValue == text }
    }
}

/*
{
  "責務": { "GraphicsSettings": "画面の設定（大きさ・フレームの上限・垂直同期・文字の大きさ・描画の細かさ）を持つ" },
  "フィールド": {
    "width": "ウィンドウの幅（ピクセル）",
    "height": "ウィンドウの高さ（ピクセル）",
    "fpsLimit": "フレームの上限（0 は上限なし）",
    "vsync": "垂直同期の有無",
    "fontSize": "文字の大きさ（ピクセル）",
    "renderQuality": "描画の細かさ（low・medium・high）"
  },
  "処理": ["設定の値を検証して作る", "設定のキーは graphics. で始まる"],
  "補足": ["GPUが無い環境では、フレームの上限を下げると負荷を抑えられる", "文字の大きさは生成する字形の大きさに効く", "描画の細かさの変更は次の起動から反映される"]
}
*/
final data class GraphicsSettings(
    val width: Int = 1280,
    val height: Int = 720,
    val fpsLimit: Int = 60,
    val vsync: Boolean = false,
    val fontSize: Int = 22,
    val renderQuality: RenderQuality = RenderQuality.MEDIUM,
) {
    init {
        require(width in 320..7680) { "graphics.width は 320 から 7680 の範囲にしてください: $width" }
        require(height in 240..4320) { "graphics.height は 240 から 4320 の範囲にしてください: $height" }
        require(fpsLimit in 0..240) { "graphics.fps は 0（上限なし）から 240 の範囲にしてください: $fpsLimit" }
        require(fontSize in 12..48) { "graphics.font_size は 12 から 48 の範囲にしてください: $fontSize" }
    }

    companion object {
        // 設定のキーの接頭辞（この型が読むキーの範囲）
        const val PREFIX = "graphics."
        private val KEYS = setOf("width", "height", "fps", "vsync", "font_size", "render_quality")

        /*
        {
          "責務": { "from": "キーと値のマップから画面の設定を作る（接頭辞の無いキーは無視する）" },
          "処理": ["graphics. のキーを集める", "未知のキーを拒否する", "値を型に直して検証する"],
          "引数": { "pairs": "設定ファイルのキーと値" },
          "戻り値": "画面の設定。キーが無ければ既定値",
          "エラー": { "IllegalArgumentException": "未知のキー、数値・真偽値でない、範囲外" }
        }
        */
        fun from(pairs: Map<String, String>): GraphicsSettings {
            val own = pairs.filterKeys { it.startsWith(PREFIX) }.mapKeys { it.key.removePrefix(PREFIX) }
            val unknown = own.keys - KEYS
            require(unknown.isEmpty()) { "未知の画面の設定があります: ${unknown.sorted().joinToString(", ")}" }
            val defaults = GraphicsSettings()
            return GraphicsSettings(
                width = intOf(own, "width") ?: defaults.width,
                height = intOf(own, "height") ?: defaults.height,
                fpsLimit = intOf(own, "fps") ?: defaults.fpsLimit,
                vsync = boolOf(own, "vsync") ?: defaults.vsync,
                fontSize = intOf(own, "font_size") ?: defaults.fontSize,
                renderQuality = renderQualityOf(own, "render_quality") ?: defaults.renderQuality,
            )
        }

        /*
        {
          "責務": { "renderQualityOf": "キーの値を描画の細かさにする（無い・不正な値は null にして既定へ戻す）" },
          "処理": ["値を列挙の値と照らす", "不正な値は例外にせず null を返す（呼び元が既定値にする）"],
          "引数": { "own": "接頭辞を外したキーと値", "key": "キー" },
          "戻り値": "描画の細かさ。キーが無い・不正な値なら null",
          "副作用": { "なし": "例外を投げない" }
        }
        */
        private fun renderQualityOf(own: Map<String, String>, key: String): RenderQuality? =
            own[key]?.let { RenderQuality.fromFileValue(it) }

        /*
        {
          "責務": { "intOf": "キーの値を整数にする（無ければ null）" },
          "引数": { "own": "接頭辞を外したキーと値", "key": "キー" },
          "戻り値": "整数。キーが無ければ null",
          "エラー": { "IllegalArgumentException": "整数でない" }
        }
        */
        private fun intOf(own: Map<String, String>, key: String): Int? {
            val text = own[key] ?: return null
            return text.toIntOrNull() ?: throw IllegalArgumentException("数値ではありません: graphics.$key=$text")
        }

        /*
        {
          "責務": { "boolOf": "キーの値を真偽値にする（無ければ null）" },
          "引数": { "own": "接頭辞を外したキーと値", "key": "キー" },
          "戻り値": "真偽値。キーが無ければ null",
          "エラー": { "IllegalArgumentException": "true か false でない" }
        }
        */
        private fun boolOf(own: Map<String, String>, key: String): Boolean? {
            val text = own[key] ?: return null
            return when (text) {
                "true" -> true
                "false" -> false
                else -> throw IllegalArgumentException("true か false にしてください: graphics.$key=$text")
            }
        }

        /*
        {
          "責務": { "fromText": "設定ファイルの文字列から画面の設定を作る" },
          "引数": { "text": "設定ファイルの中身" },
          "戻り値": "画面の設定"
        }
        */
        fun fromText(text: String): GraphicsSettings = from(SettingsText.parse(text))
    }
}
