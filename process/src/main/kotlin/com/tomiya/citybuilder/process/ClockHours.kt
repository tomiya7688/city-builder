package com.tomiya.citybuilder.process

/*
{
  "責務": { "ClockHours": "論理時刻から一日の時（0〜23）を求める（一時間の長さはバランスデータ）" },
  "フィールド": { "msPerHour": "ゲーム内の一時間の長さ（ミリ秒、1 以上）" },
  "処理": ["論理時刻を一時間の長さで割り、24 で割った余りを時とする"],
  "副作用": {},
  "エラー": { "IllegalArgumentException": "一時間の長さが 1 未満" }
}
*/
final class ClockHours(private val msPerHour: Long) {
    init {
        require(msPerHour >= 1L) { "一時間の長さは 1 以上である必要があります: $msPerHour" }
    }

    /*
    {
      "責務": { "hourOf": "論理時刻の一日の時（0〜23）を返す" },
      "引数": { "nowMs": "論理時刻（ミリ秒、0 以上）" },
      "戻り値": { "hour": "一日の時（0〜23）" },
      "エラー": { "IllegalArgumentException": "論理時刻が負" }
    }
    */
    fun hourOf(nowMs: Long): Int {
        require(nowMs >= 0L) { "論理時刻は 0 以上である必要があります: $nowMs" }
        return ((nowMs / msPerHour) % 24L).toInt()
    }
}
