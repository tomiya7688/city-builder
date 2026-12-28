package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.SimulationSettings

/*
{
  "責務": { "SettingsOperation": "グラフィックと処理の設定の現在の値を、CLI の文字として表示する（読み取りだけ）" },
  "処理": [
    "引数が無い時は、各値を「名前: 値」の行にする（グラフィックの次に処理）",
    "引数がある時は、値を変えず、変更は次の起動から設定ファイルで行うと案内する"
  ],
  "補足": [
    "状態を変えない（読み取り専用）",
    "Operation の種類にはしない。OperationParser と OperationRunner への接続は別の変更で行う"
  ]
}
*/
object SettingsOperation {
    // 引数付きの「設定 ...」へ返す案内（値は変えない）
    const val CHANGE_NOTICE = "変更は次の起動から、設定ファイルで行います"

    /*
    {
      "責務": { "run": "「設定」の引数に応じて、表示の文字か案内の文字を返す" },
      "引数": {
        "args": "操作名の後の語",
        "graphics": "現在の画面の設定",
        "simulation": "現在の処理の設定"
      },
      "戻り値": { "String": "引数が無ければ設定の行を改行でつないだ文字。引数があれば案内の文字" },
      "副作用": { "なし": "設定の値は変えない" }
    }
    */
    fun run(args: List<String>, graphics: GraphicsSettings, simulation: SimulationSettings): String =
        if (args.isEmpty()) show(graphics, simulation).joinToString("\n") else CHANGE_NOTICE

    /*
    {
      "責務": { "show": "グラフィックと処理の設定の現在の値を、「名前: 値」の行の並びにする" },
      "引数": {
        "graphics": "現在の画面の設定",
        "simulation": "現在の処理の設定"
      },
      "戻り値": { "List<String>": "全項目の行（グラフィック 6 行、処理 2 行）" },
      "副作用": { "なし": "設定の値は変えない" },
      "補足": ["fps の 0 は上限なしなので、その旨を添える", "真偽は 有効 と 無効 で書く"]
    }
    */
    fun show(graphics: GraphicsSettings, simulation: SimulationSettings): List<String> = listOf(
        "ウィンドウの幅: ${graphics.width}",
        "ウィンドウの高さ: ${graphics.height}",
        "フレームの上限: ${fpsText(graphics.fpsLimit)}",
        "垂直同期: ${onOff(graphics.vsync)}",
        "文字の大きさ: ${graphics.fontSize}",
        "描画の細かさ: ${graphics.renderQuality.label}（${graphics.renderQuality.fileValue}）",
        "一歩の長さ: ${simulation.stepMillis} ミリ秒",
        "自動の時刻の進み: ${onOff(simulation.realtime)}",
    )

    /*
    {
      "責務": { "fpsText": "フレームの上限の値を、0 の意味を添えた文字にする" },
      "引数": { "fps": "フレームの上限（0 は上限なし）" },
      "戻り値": { "String": "表示の文字" }
    }
    */
    private fun fpsText(fps: Int): String = if (fps == 0) "0（上限なし）" else fps.toString()

    /*
    {
      "責務": { "onOff": "真偽を 有効 か 無効 の文字にする" },
      "引数": { "flag": "真偽の値" },
      "戻り値": { "String": "有効 または 無効" }
    }
    */
    private fun onOff(flag: Boolean): String = if (flag) "有効" else "無効"
}
