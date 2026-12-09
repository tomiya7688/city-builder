package com.tomiya.citybuilder.ui

/*
{
  "責務": { "ScreenTextLayout": "画面の文字を、一行の桁数と表示の行数の上限に収まるよう並べ直す" },
  "処理": ["一行を指定の桁数で区切る", "行数が上限を超えたら新しい方を残す"],
  "補足": [
    "桁は文字の数で数える（全角は一文字を一桁として扱う近似）",
    "コードポイント単位で区切り、サロゲートペアの文字を壊さない",
    "フォントの実際の幅は見ない。幅の厳密な折り返しは描画の段階で別に扱う",
    "改行は wrapAll で先に分ける"
  ]
}
*/
object ScreenTextLayout {
    /*
    {
      "責務": { "wrap": "一行の文字列を、指定の桁数ごとに区切った行のリストにする" },
      "処理": ["空の文字列は空のリストを返す", "コードポイントを数えて桁数ごとに切る"],
      "引数": { "text": "区切る元の文字列（改行を含まない一行）", "columns": "一行に置く最大の桁数（一以上）" },
      "戻り値": "区切った行のリスト。各行は columns 桁以下",
      "エラー": { "IllegalArgumentException": "columns が一未満の時" }
    }
    */
    fun wrap(text: String, columns: Int): List<String> {
        require(columns >= 1) { "桁数は一以上が必要です: $columns" }
        if (text.isEmpty()) return emptyList()
        // コードポイントの列に変換して、桁数ごとに文字列へ戻す
        val codePoints = text.codePoints().toArray()
        return codePoints.toList()
            .chunked(columns)
            .map { chunk -> chunk.joinToString("") { Character.toString(it) } }
    }

    /*
    {
      "責務": { "wrapAll": "改行を含む文字列を、改行ごとに分けてから桁数で区切る" },
      "処理": ["改行で分ける", "空の行は空のまま残す", "各行を wrap で区切る"],
      "引数": { "text": "区切る元の文字列（改行を含んでよい）", "columns": "一行に置く最大の桁数（一以上）" },
      "戻り値": "区切った行のリスト"
    }
    */
    fun wrapAll(text: String, columns: Int): List<String> =
        text.split('\n').flatMap { line -> if (line.isEmpty()) listOf("") else wrap(line, columns) }

    /*
    {
      "責務": { "fit": "頭の文字・入力行・結果を、画面の行数の上限に収める" },
      "処理": ["頭と入力行を合わせて上限に収める（古い頭から捨て、入力行は残す）", "残りの行数の分だけ結果を先頭から置く"],
      "引数": { "head": "時刻や案内の行（上から順）", "input": "入力中の行（入力行は必ず残す）", "result": "直前の結果の行（先頭から置く）", "maxLines": "表示できる最大の行数（一以上）" },
      "戻り値": "上限以下の行のリスト（頭、入力、結果の順）",
      "補足": ["結果は一つのメッセージなので、先頭から置いて末尾を省く"]
    }
    */
    fun fit(head: List<String>, input: List<String>, result: List<String>, maxLines: Int): List<String> {
        val headAndInput = limitLines(head + input, maxLines)
        val budget = maxLines - headAndInput.size
        return headAndInput + result.take(budget)
    }

    /*
    {
      "責務": { "limitLines": "行のリストを上限の行数に収め、新しい行を残す" },
      "処理": ["上限以下ならそのまま返す", "上限を超えたら末尾（新しい方）の行だけを残す"],
      "引数": { "lines": "表示する行（古い順）", "maxLines": "表示できる最大の行数（一以上）" },
      "戻り値": "上限以下の行のリスト",
      "エラー": { "IllegalArgumentException": "maxLines が一未満の時" }
    }
    */
    fun limitLines(lines: List<String>, maxLines: Int): List<String> {
        require(maxLines >= 1) { "行数の上限は一以上が必要です: $maxLines" }
        return if (lines.size <= maxLines) lines else lines.subList(lines.size - maxLines, lines.size).toList()
    }
}
