package com.tomiya.citybuilder.ui

/*
{
  "責務": { "CommandSession": "一行の入力（CommandLine）を確定したら、受け取った処理へ渡し、結果の文字を保持する" },
  "フィールド": {
    "line": "入力中の一行",
    "handle": "確定した一行を処理して結果の文字を返す（例: DemolitionCommandText.run）",
    "last": "直前の結果の文字（まだ無ければ空）"
  },
  "処理": [
    "文字の追加と削除を一行に反映する",
    "確定では空の一行を無視し、それ以外を処理へ渡して結果を保持する"
  ],
  "副作用": { "line": "確定で空になる", "last": "確定で結果に変わる" },
  "補足": [
    "libGDX の入力には依存しない。キーの種類を文字と削除と確定に直して呼ぶ",
    "処理の中の操作（撤去など）の検査は処理の側が持つ"
  ]
}
*/
final class CommandSession(
    private val handle: (String) -> String,
) {
    private val line = CommandLine()
    private var last = ""

    /*
    {
      "責務": { "typed": "利用者が打った一文字を一行に加える" },
      "引数": { "char": "打った文字" }
    }
    */
    fun typed(char: Char) {
        line.type(char)
    }

    /*
    {
      "責務": { "backspace": "一行の末尾の一文字を消す" }
    }
    */
    fun backspace() {
        line.backspace()
    }

    /*
    {
      "責務": { "enter": "一行を確定して処理し、結果の文字を返す（空の一行は処理しない）" },
      "処理": ["一行を確定する", "空なら何もしない", "空でなければ処理へ渡し、結果を保持する"],
      "戻り値": { "message": "結果の文字（空の一行なら null）" },
      "副作用": { "line": "空になる", "last": "結果に変わる" }
    }
    */
    fun enter(): String? {
        val text = line.submit()
        if (text.isEmpty()) return null
        last = handle(text)
        return last
    }

    /*
    {
      "責務": { "currentLine": "入力中の一行を返す（読み取りのみ。画面の入力欄に出す）" },
      "戻り値": { "line": "入力中の文字列" }
    }
    */
    fun currentLine(): String = line.text()

    /*
    {
      "責務": { "notice": "操作を行わずに、画面の結果の行へ案内の文字を出す" },
      "引数": { "message": "出す案内の文字" },
      "副作用": { "last": "結果の行を案内の文字にする" },
      "補足": ["入力欄の文字は変えない"]
    }
    */
    fun notice(message: String) {
        last = message
    }

    /*
    {
      "責務": { "lastMessage": "直前の結果の文字を返す（読み取りのみ）" },
      "戻り値": { "message": "直前の結果（まだ無ければ空）" }
    }
    */
    fun lastMessage(): String = last
}
