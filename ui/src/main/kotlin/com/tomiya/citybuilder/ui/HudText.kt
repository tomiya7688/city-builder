package com.tomiya.citybuilder.ui

/*
{
  "責務": { "HudText": "画面の上部バーに出す、時刻・残高・操作モードの一行を作る" },
  "補足": ["表示の文字だけを作る。描画は CityBuilderApp が行う"]
}
*/
object HudText {
    /*
    {
      "責務": { "line": "時刻・残高・操作モードを、区切りの空白で並べた一行にする" },
      "処理": ["時刻、残高、操作の順に、全角の空白で区切る"],
      "引数": {
        "time": "時刻の文字（例: 時刻: 4000 ミリ秒）",
        "balance": "残高（0 以上）",
        "mode": "操作モードの名前（道路・区画など）"
      },
      "戻り値": "上部バーに出す一行の文字"
    }
    */
    fun line(time: String, balance: Long, mode: String): String = "$time　残高 $balance　操作 $mode"
}
