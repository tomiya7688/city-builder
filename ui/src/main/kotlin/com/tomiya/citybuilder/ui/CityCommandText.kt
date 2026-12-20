package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.CityBalanceReader

/*
{
  "責務": { "CityCommandText": "一行の入力を解析し、操作を実行して、結果の文字を返す（CLI と文字の画面の入り口）" },
  "フィールド": {
    "runner": "解析した操作を実行する（都市へつながる）",
    "housingCapacity": "住宅の建設で容量を省略した時の定員（設定値。既定は 4）"
  },
  "処理": [
    "入力を OperationParser で解析する",
    "解析できた操作は OperationRunner で実行し、その結果の文字を返す",
    "解析できなければ、理由の文字を返す（都市の状態は変えない）"
  ],
  "副作用": { "runner": "解析できた操作だけ、都市の状態を変えることがある" },
  "補足": ["DemolitionCommandText は、この入り口に吸収される（撤去は操作の一つ）"]
}
*/
final class CityCommandText(
    private val runner: OperationRunner,
    private val housingCapacity: Int = CityBalanceReader.DEFAULT_HOUSING_CAPACITY,
) {
    /*
    {
      "責務": { "run": "一行を解析して実行し、結果の文字を返す" },
      "引数": { "line": "利用者が入力した一行" },
      "戻り値": { "message": "結果、または理由の文字" },
      "副作用": { "runner": "解析できた操作を実行する" }
    }
    */
    fun run(line: String): String = when (val parsed = OperationParser.parse(line, housingCapacity)) {
        is ParsedOperation -> runner.run(parsed.operation)
        is ParseRejected -> parsed.reason
    }
}
