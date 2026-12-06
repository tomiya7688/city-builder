package com.tomiya.citybuilder.process

/*
{
  "責務": { "TrafficClock": "交通の論理時刻を、一定の刻みで進める" },
  "フィールド": {
    "stepMs": "一歩の長さ（ミリ秒、正の値）",
    "nowMs": "現在の論理時刻（ミリ秒、0 から始まる）"
  },
  "処理": ["一歩ごとに論理時刻を刻みの分だけ進める", "時刻が溢れる時は進めずに拒否する"],
  "副作用": { "nowMs": "進める" },
  "補足": ["時刻は一歩ごとに単調に増える。巻き戻しは行わない"]
}
*/
final class TrafficClock(private val stepMs: Long) {
    // 現在の論理時刻（ミリ秒）
    private var nowMs: Long = 0L

    init {
        require(stepMs > 0L) { "一歩の長さは正の値である必要があります: $stepMs" }
    }

    /*
    {
      "責務": { "now": "現在の論理時刻を返す" },
      "戻り値": { "nowMs": "現在の論理時刻（ミリ秒）" },
      "副作用": { "なし": "読み取りのみ" }
    }
    */
    fun now(): Long = nowMs

    /*
    {
      "責務": { "advance": "論理時刻を一歩分進め、進んだ後の時刻を返す" },
      "処理": ["溢れないかを検査する", "刻みの分だけ時刻を進める"],
      "戻り値": { "nowMs": "進んだ後の論理時刻（ミリ秒）" },
      "副作用": { "nowMs": "一歩分進める" },
      "エラー": { "IllegalArgumentException": "時刻が溢れる" }
    }
    */
    fun advance(): Long {
        require(nowMs <= Long.MAX_VALUE - stepMs) { "論理時刻が溢れます" }
        nowMs += stepMs
        return nowMs
    }
}
