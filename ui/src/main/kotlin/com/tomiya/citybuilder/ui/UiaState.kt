package com.tomiya.citybuilder.ui

import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/*
{
  "責務": { "UiaElement": "UIA に公開する画面の要素一つ（役割・名前・画面上の位置と大きさ）を表す" },
  "フィールド": {
    "role": "要素の役割（例: button）",
    "name": "要素の名前（読み上げられる文字）",
    "x": "画面上の左端の x（px、既定は 0）",
    "y": "画面上の y（px、既定は 0）",
    "width": "幅（px、既定は 0）",
    "height": "高さ（px、既定は 0）"
  },
  "補足": ["クラスは final で、値の比較ができるように data class にする", "x・y・width・height は既定の 0 にしておけば、位置を渡さない呼び出しもそのまま使える"]
}
*/
final data class UiaElement(
    val role: String,
    val name: String,
    val x: Int = 0,
    val y: Int = 0,
    val width: Int = 0,
    val height: Int = 0,
)

/*
{
  "責務": { "UiaState": "UIA（Windows の UI Automation）が要素として公開する画面の内容を一つにまとめる" },
  "処理": ["時刻・案内・入力中の一行・直前の結果・盤面の数・画面の要素の一覧を保持する", "JSON 文字列に直して返す"],
  "フィールド": {
    "clock": "時刻の表示",
    "guide": "操作の案内",
    "input": "入力中の一行",
    "result": "直前の結果（空でもよい）",
    "roads": "道路の数",
    "plots": "区画の数",
    "buildings": "建物の数",
    "elements": "UIA に公開する画面の要素の一覧（既定は空）"
  },
  "補足": ["盤面の個々のセルは公開しない（量が多いため、数だけを出す）"]
}
*/
final data class UiaState(
    val clock: String,
    val guide: String,
    val input: String,
    val result: String,
    val roads: Int,
    val plots: Int,
    val buildings: Int,
    val elements: List<UiaElement> = emptyList(),
) {
    /*
    {
      "責務": { "toJson": "状態を、読み取り側（windows-uia）が読める JSON の文字列にする" },
      "処理": ["文字列の特殊文字を JSON の書き方にエスケープする", "キーの順番を固定して組み立てる"],
      "戻り値": "JSON の文字列（改行なし）",
      "補足": ["同じ状態なら、必ず同じ文字列になる（書き込みの重複を防ぐため）"]
    }
    */
    fun toJson(): String = buildString {
        append('{')
        append("\"clock\":").append(quote(clock)).append(',')
        append("\"guide\":").append(quote(guide)).append(',')
        append("\"input\":").append(quote(input)).append(',')
        append("\"result\":").append(quote(result)).append(',')
        append("\"roads\":").append(roads).append(',')
        append("\"plots\":").append(plots).append(',')
        append("\"buildings\":").append(buildings).append(',')
        // 要素の一覧は、要素ごとに role と name を順番に書く
        append("\"elements\":[")
        elements.forEachIndexed { index, element ->
            if (index > 0) append(',')
            append("{\"role\":").append(quote(element.role))
            append(",\"name\":").append(quote(element.name))
            // 画面上の位置と大きさは、name の後に x・y・width・height の順で書く
            append(",\"x\":").append(element.x)
            append(",\"y\":").append(element.y)
            append(",\"width\":").append(element.width)
            append(",\"height\":").append(element.height).append('}')
        }
        append(']')
        append('}')
    }

    private companion object {
        /*
        {
          "責務": { "quote": "文字列を JSON の文字列リテラルにする" },
          "引数": { "text": "書く文字列" },
          "戻り値": "前後の引用符と、必要な箇所のエスケープを付けた文字列"
        }
        */
        fun quote(text: String): String {
            val out = StringBuilder("\"")
            for (ch in text) {
                when {
                    ch == '"' -> out.append("\\\"")
                    ch == '\\' -> out.append("\\\\")
                    ch == '\n' -> out.append("\\n")
                    ch == '\r' -> out.append("\\r")
                    ch == '\t' -> out.append("\\t")
                    // 制御文字は \uXXXX で書く
                    ch < ' ' -> out.append(String.format("\\u%04x", ch.code))
                    else -> out.append(ch)
                }
            }
            return out.append('"').toString()
        }
    }
}

/*
{
  "責務": {
    "UiaStateFile": "UIA の状態を、指定された場所へ JSON として書く（内容が変わった時だけ書く）"
  }
}
*/
final class UiaStateFile(private val target: Path) {
    // 直前に書いた内容（同じ内容なら書き直さない）
    private var lastWritten: String? = null
    // 書き込みに失敗したことを、一度だけ知らせるためのフラグ
    private var reported = false

    /*
    {
      "責務": { "publish": "画面の状態を状態ファイルへ書く（内容が変わった時だけ）" },
      "処理": ["JSON にして、前回と同じなら何もしない", "一時ファイルへ書いてから置き換える（読み手が途中の内容を読まないように）"],
      "引数": { "state": "書く画面の状態" },
      "副作用": { "ファイル": "状態ファイルを作る・置き換える" },
      "エラー": { "IOException": "書けない時は一度だけ標準エラーに出し、画面の処理は続ける" }
    }
    */
    fun publish(state: UiaState) {
        val json = state.toJson()
        if (json == lastWritten) return
        try {
            val temp = target.resolveSibling(target.fileName.toString() + ".tmp")
            Files.write(temp, json.toByteArray(StandardCharsets.UTF_8))
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING)
            lastWritten = json
        } catch (error: IOException) {
            if (!reported) {
                reported = true
                System.err.println("UIA の状態ファイルへ書けません: ${error.message}")
            }
        }
    }
}
