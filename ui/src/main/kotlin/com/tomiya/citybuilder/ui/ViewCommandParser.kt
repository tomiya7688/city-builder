package com.tomiya.citybuilder.ui

/*
{
  "責務": { "ViewCommandParseResult": "視点の一行の解析の結果（命令か、理由つきの拒否）" },
  "補足": ["命令（ViewCommandParsed）と拒否の理由（ViewCommandRejected）の二つだけを持つ", "OperationParser の ParseResult とは別の型（名前を衝突させない）"]
}
*/
sealed interface ViewCommandParseResult

/*
{
  "責務": { "ViewCommandParsed": "解析に成功した視点の命令を持つ" },
  "フィールド": { "command": "解析した視点の命令" }
}
*/
final data class ViewCommandParsed(val command: ViewCommand) : ViewCommandParseResult

/*
{
  "責務": { "ViewCommandRejected": "解析できなかった理由を持つ" },
  "フィールド": { "reason": "利用者に見せる理由の文字（日本語）" }
}
*/
final data class ViewCommandRejected(val reason: String) : ViewCommandParseResult

/*
{
  "責務": { "ViewCommand": "視点（カメラ）への命令を表す。実行はしない" },
  "補足": ["回転・傾きは増分（度）、ズームは倍率、戻すは既定の視点への復帰"]
}
*/
sealed interface ViewCommand

/*
{
  "責務": { "ViewRotate": "視点の yaw を増分の度だけ回す命令" },
  "フィールド": { "degrees": "回す角度（度）。正でも負でもよい" }
}
*/
final data class ViewRotate(val degrees: Double) : ViewCommand

/*
{
  "責務": { "ViewTilt": "視点の pitch を増分の度だけ傾ける命令" },
  "フィールド": { "degrees": "傾ける角度（度）。正でも負でもよい" }
}
*/
final data class ViewTilt(val degrees: Double) : ViewCommand

/*
{
  "責務": { "ViewZoom": "視点の倍率を変える命令" },
  "フィールド": { "factor": "倍率。0 より大きい数" }
}
*/
final data class ViewZoom(val factor: Double) : ViewCommand

/*
{
  "責務": { "ViewReset": "視点を既定の位置と向きに戻す命令" },
  "補足": ["引数を持たない"]
}
*/
data object ViewReset : ViewCommand

/*
{
  "責務": { "ViewCommandParser": "一行の文字（視点の文法）を、視点の命令（ViewCommand）へ直す。実行はしない" },
  "処理": [
    "前後の空白を取り除き、全角と半角の空白で区切る",
    "先頭の語が「視点」でなければ拒否する",
    "二つ目の語で命令を決め、引数の数と数値の形を検査する",
    "形や値が違えば、どこが違うかを日本語の一行の理由で返す"
  ],
  "補足": [
    "状態（カメラ）へは触れない（純粋な解析）",
    "数値は十進の数（整数・小数、符号つき可）だけ受け付ける。NaN や Infinity、指数表記は受け付けない",
    "ズームの倍率は 0 より大きい数だけ受け付ける"
  ]
}
*/
object ViewCommandParser {
    /*
    {
      "責務": { "parse": "一行を解析して、命令か理由のどちらかを返す" },
      "引数": { "line": "利用者が入力した一行" },
      "戻り値": { "ViewCommandParseResult": "視点の命令、または理由を持つ拒否" },
      "副作用": { "なし": "状態を変えない" }
    }
    */
    fun parse(line: String): ViewCommandParseResult {
        // 前後の空白を取り除いてから、全角と半角の空白で語に分ける
        val words = line.trim().split(SEPARATOR).filter { it.isNotEmpty() }
        if (words.isEmpty() || words[0] != HEAD) return ViewCommandRejected(HEAD_HINT)
        val args = words.drop(1)
        if (args.isEmpty()) return ViewCommandRejected(HEAD_HINT)
        return when (args[0]) {
            "回転" -> angle(args.drop(1), "視点 回転 <度>") { ViewRotate(it) }
            "傾き" -> angle(args.drop(1), "視点 傾き <度>") { ViewTilt(it) }
            "ズーム" -> zoom(args.drop(1))
            "戻す" -> exact(args.drop(1), ViewReset, "視点 戻す")
            else -> ViewCommandRejected("不明な視点の命令です: ${args[0]}。$HEAD_HINT")
        }
    }

    /*
    {
      "責務": { "angle": "回転と傾きの引数（度）を読み、命令を作る" },
      "引数": { "args": "命令名の後の語", "usage": "正しい形の文字", "make": "度から命令を作る関数" },
      "戻り値": { "ViewCommandParseResult": "命令、または理由を持つ拒否" }
    }
    */
    private fun angle(args: List<String>, usage: String, make: (Double) -> ViewCommand): ViewCommandParseResult {
        if (args.size != 1) return badUsage(usage, args)
        val degrees = number(args[0]) ?: return ViewCommandRejected("度は数値で指定してください: ${args[0]}")
        return ViewCommandParsed(make(degrees))
    }

    /*
    {
      "責務": { "zoom": "ズームの引数（倍率）を読む" },
      "引数": { "args": "命令名の後の語" },
      "戻り値": { "ViewCommandParseResult": "ズームの命令、または理由を持つ拒否" },
      "補足": ["倍率は 0 より大きい数だけ受け付ける"]
    }
    */
    private fun zoom(args: List<String>): ViewCommandParseResult {
        val usage = "視点 ズーム <倍率>"
        if (args.size != 1) return badUsage(usage, args)
        val factor = number(args[0]) ?: return ViewCommandRejected("倍率は数値で指定してください: ${args[0]}")
        if (factor <= 0.0) return ViewCommandRejected("倍率は 0 より大きい数で指定してください: ${args[0]}")
        return ViewCommandParsed(ViewZoom(factor))
    }

    /*
    {
      "責務": { "exact": "引数のない命令（戻す）を確かめる" },
      "引数": { "args": "命令名の後の語", "command": "引数がない時の命令", "usage": "正しい形の文字" },
      "戻り値": { "ViewCommandParseResult": "命令、または引数があった時の理由" }
    }
    */
    private fun exact(args: List<String>, command: ViewCommand, usage: String): ViewCommandParseResult =
        if (args.isEmpty()) ViewCommandParsed(command) else badUsage(usage, args)

    /*
    {
      "責務": { "badUsage": "形が違う時の使い方の理由を作る" },
      "引数": { "usage": "正しい形の文字", "args": "受け取った語" },
      "戻り値": { "ViewCommandRejected": "使い方を含む拒否" }
    }
    */
    private fun badUsage(usage: String, args: List<String>): ViewCommandRejected =
        ViewCommandRejected("使い方: $usage（受け取った引数は ${args.size} 個です）")

    /*
    {
      "責務": { "number": "十進の数（整数・小数、符号つき可）の語を読む" },
      "引数": { "word": "語" },
      "戻り値": { "Double?": "数、または形が違う時は null" }
    }
    */
    private fun number(word: String): Double? {
        if (!NUMBER.matches(word)) return null
        return word.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    private const val HEAD = "視点"
    private const val HEAD_HINT = "視点の命令: 視点 回転 <度> / 視点 傾き <度> / 視点 ズーム <倍率> / 視点 戻す"
    private val SEPARATOR = Regex("[\\s　]+")

    // 符号つきの十進の数。指数表記・NaN・Infinity は含めない
    private val NUMBER = Regex("[+-]?(\\d+(\\.\\d+)?|\\.\\d+)")
}
