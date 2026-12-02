package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.SimulationClock

/*
{
  "責務": { "ClockOverlayText": "Processの論理時刻を画面表示用の文字列へ変換する（読み取り専用）" },
  "フィールド": { "clock": "表示元の論理時刻（参照のみ、変更しない）" },
  "処理": ["論理時刻を読み取る", "表示用の文字列を組み立てる"],
  "副作用": {},
  "補足": ["Processの状態を変更しない", "Dataへは依存しない"]
}
*/
final class ClockOverlayText(private val clock: SimulationClock) {

    /*
    {
      "責務": { "label": "現在の論理時刻の表示文字列を返す" },
      "処理": ["論理時刻を読み取る", "表示用の文字列へ整形する"],
      "戻り値": { "label": "例: tick=120 の形式の文字列" }
    }
    */
    fun label(): String {
        // 読み取り専用で時刻を取得し、表示だけに使う
        val tick = clock.tick
        return "tick=$tick"
    }
}
