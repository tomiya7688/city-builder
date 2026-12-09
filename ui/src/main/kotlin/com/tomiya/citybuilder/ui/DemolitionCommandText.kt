package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.BuildingId
import com.tomiya.citybuilder.process.CommandResult

/*
{
  "責務": { "DemolitionCommandText": "画面の一行入力（撤去 建物番号）を、撤去の操作へ渡し、結果を文字で返す" },
  "フィールド": {
    "demolish": "撤去の操作（Processの CityCommands.demolishBuilding を渡す。UIは検査を持たない）"
  },
  "処理": [
    "入力の前後の空白を取り除く",
    "「撤去 番号」の形なら建物番号に直して撤去の操作を呼ぶ",
    "成功と拒否の理由を、利用者に見せる文字にする",
    "形が違う入力は、使い方を返す"
  ],
  "副作用": { "demolish": "撤去の操作を通して都市の状態を変えることがある（拒否なら変えない）" },
  "補足": [
    "Processの状態を直接変更しない（変更は撤去の操作だけが行う）",
    "建物番号は1以上の整数だけ受け付ける",
    "Dataへは依存しない"
  ]
}
*/
final class DemolitionCommandText(
    private val demolish: (BuildingId) -> CommandResult,
) {

    /*
    {
      "責務": { "run": "一行の入力を読み、撤去の結果の文字を返す" },
      "処理": ["入力を整える", "撤去の形なら番号を読む", "撤去の操作を呼び、結果を文字にする"],
      "引数": { "line": "利用者が入力した一行" },
      "戻り値": { "message": "結果または使い方の文字" },
      "副作用": { "demolish": "撤去の操作を呼ぶことがある" }
    }
    */
    fun run(line: String): String {
        val match = PATTERN.matchEntire(line.trim()) ?: return USAGE
        val raw = match.groupValues[1].toLongOrNull() ?: return "建物番号が大きすぎます: ${match.groupValues[1]}"
        if (raw < 1L) return "建物番号は 1 以上です: $raw"
        val id = BuildingId(raw)
        val result = demolish(id)
        return if (result.ok) "撤去を始めました（建物 $raw）" else "撤去できません: ${result.reason}"
    }

    private companion object {
        // 「撤去 番号」の形（番号は数字だけ）
        val PATTERN = Regex("""撤去\s+(\d+)""")
        const val USAGE = "使い方: 撤去 <建物番号>"
    }
}
