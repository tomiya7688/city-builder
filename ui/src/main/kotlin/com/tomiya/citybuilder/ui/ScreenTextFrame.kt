package com.tomiya.citybuilder.ui

/*
{
  "責務": { "ScreenTextFrame": "画面に出す文字の行を、描画の方法（GPUの画面・文字だけの画面）によらず同じ内容に組み立てる" },
  "処理": ["時刻・案内・入力行・結果を、行数の上限に収まる順に並べる"],
  "補足": ["GPUの画面と文字だけの画面が同じ文言を出すよう、文言と並べ方を一箇所に置く"]
}
*/
object ScreenTextFrame {
    // 操作の案内（操作の名前の一覧。書き方は ヘルプ で出す）
    const val GUIDE = "操作: 道路 区画 用途 建設 撤去 経済 時刻 状態 ヘルプ（ヘルプで書き方）"
    // 一行に置く桁数と、画面に出す行数の上限（全角一文字を一桁として数える）
    const val COLUMNS = 40
    // 文字の帯に出す行数の上限（帯が窓の高さの半分を超えないため）
    const val MAX_LINES = 8

    /*
    {
      "責務": { "lines": "時刻・案内・入力行・直前の結果から、表示する行のリストを作る" },
      "処理": ["時刻と案内を区切って頭にする", "入力行を区切る", "結果を改行と桁数で区切る", "行数の上限に収める"],
      "引数": { "clockLabel": "時刻の表示文字列", "input": "入力中の一行", "message": "直前の結果（空でもよい）" },
      "戻り値": "表示する行（上から順）",
      "補足": ["入力行は上限を超えても残す"]
    }
    */
    fun lines(clockLabel: String, input: String, message: String): List<String> {
        // 時刻は上部バーに出すため、空の時刻は行に出さない
        val clockLines = if (clockLabel.isEmpty()) emptyList() else ScreenTextLayout.wrapAll(clockLabel, COLUMNS)
        val head = clockLines + ScreenTextLayout.wrapAll(GUIDE, COLUMNS)
        val inputLines = ScreenTextLayout.wrapAll("> $input", COLUMNS)
        val resultLines = ScreenTextLayout.wrapAll(message, COLUMNS)
        return ScreenTextLayout.fit(head, inputLines, resultLines, MAX_LINES)
    }
}
