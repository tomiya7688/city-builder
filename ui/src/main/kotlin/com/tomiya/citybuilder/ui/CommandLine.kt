package com.tomiya.citybuilder.ui

/*
{
  "責務": { "CommandLine": "利用者が打つ一行の入力を組み立てる（文字の追加・削除・確定）。撤去などの操作は行わない" },
  "フィールド": { "buffer": "入力中の文字列（確定までの途中の一行）" },
  "処理": [
    "文字を末尾に追加する（改行などの制御文字は無視する）",
    "末尾の一文字を削除する（空なら何もしない）",
    "前後の空白を取り除いて一行を返し、入力を空にする"
  ],
  "副作用": { "buffer": "追加・削除・確定で変わる" },
  "補足": [
    "描画や入力の受け口（libGDX）には依存しない。画面の入力は呼び出し側が文字を渡す",
    "確定した一行は DemolitionCommandText などへ渡す"
  ]
}
*/
final class CommandLine {
    private val buffer = StringBuilder()

    /*
    {
      "責務": { "text": "入力中の一行を返す（読み取りのみ）" },
      "戻り値": { "text": "入力中の文字列" }
    }
    */
    fun text(): String = buffer.toString()

    /*
    {
      "責務": { "type": "一文字を末尾に追加する" },
      "処理": ["制御文字（改行・タブなど）は無視する", "それ以外を末尾に追加する"],
      "引数": { "char": "利用者が打った文字" }
    }
    */
    fun type(char: Char) {
        // 制御文字は一行の入力に含めない（Enter や Tab は別の操作として扱う）
        if (char.isISOControl()) return
        buffer.append(char)
    }

    /*
    {
      "責務": { "backspace": "末尾の一文字を削除する" },
      "処理": ["空なら何もしない", "末尾の一文字を取り除く"]
    }
    */
    fun backspace() {
        if (buffer.isEmpty()) return
        buffer.deleteCharAt(buffer.length - 1)
    }

    /*
    {
      "責務": { "submit": "入力を確定して一行を返し、入力を空にする" },
      "処理": ["前後の空白を取り除いた一行を作る", "入力を空にする"],
      "戻り値": { "line": "確定した一行（空白のみなら空文字）" },
      "副作用": { "buffer": "空になる" }
    }
    */
    fun submit(): String {
        val line = buffer.toString().trim()
        buffer.clear()
        return line
    }
}
