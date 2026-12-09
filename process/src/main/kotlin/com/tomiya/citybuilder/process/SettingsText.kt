package com.tomiya.citybuilder.process

/*
{
  "責務": { "SettingsText": "設定ファイルの key=value の行を読み、キーと値の組にする" },
  "処理": ["空行と # で始まる行は読まない", "key=value の形を確かめる", "キーの重複を拒否する"],
  "補足": ["設定の意味は読まない（グラフィックと処理の設定は、それぞれの型が検証する）"]
}
*/
object SettingsText {
    /*
    {
      "責務": { "parse": "設定の文字列を、キーと値の組のマップにする" },
      "処理": ["行ごとに読む", "= で二つに分ける", "キーが空・重複なら拒否する"],
      "引数": { "text": "設定ファイルの中身" },
      "戻り値": "キーから値へのマップ（入力の順）",
      "エラー": { "IllegalArgumentException": "= が無い、キーが空、キーが重複" }
    }
    */
    fun parse(text: String): Map<String, String> {
        val pairs = linkedMapOf<String, String>()
        text.lines().forEachIndexed { index, raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEachIndexed
            val eq = line.indexOf('=')
            require(eq > 0) { "${index + 1} 行目は key=value の形にしてください: $line" }
            val key = line.substring(0, eq).trim()
            val value = line.substring(eq + 1).trim()
            require(!pairs.containsKey(key)) { "キーが重複しています: $key" }
            pairs[key] = value
        }
        return pairs
    }
}
