package com.tomiya.citybuilder.process

/*
{
  "責務": { "TravelPrediction": "一つの区間上の移動について、基準時刻の進捗と速度から到達時刻を予測する不変の値" },
  "フィールド": {
    "segmentLengthMm": "区間の長さ（ミリメートル、1以上）",
    "anchorAtMs": "進捗を確定させた基準時刻（ミリ秒、0以上）",
    "traveledAtAnchorMicroMm": "基準時刻までに進んだ距離（マイクロメートル＝mmの1000分の1、0以上、区間長×1000以下）",
    "speedMmPerSecond": "基準時刻以降の速度（ミリメートル毎秒、1以上）"
  },
  "処理": [
    "基準時刻の進捗と速度から到達時刻を切り上げで求める",
    "任意の時刻の進捗を、速度に従って求める（区間長で頭打ち）",
    "変更時刻で進捗を確定し、新しい速度の予測を作る（再アンカー）"
  ],
  "エラー": {
    "IllegalArgumentException": "長さ・速度・進捗の範囲外、基準時刻より前の時刻の問い合わせや再アンカー"
  },
  "補足": [
    "すべて整数で計算し、同じ入力で同じ結果になる",
    "再アンカーは変更前の速度で変更時刻まで進めた位置を基準にするので、瞬間移動しない（RUNTIME_PROTOCOL §5）"
  ]
}
*/
final data class TravelPrediction(
    val segmentLengthMm: Long,
    val anchorAtMs: Long,
    val traveledAtAnchorMicroMm: Long,
    val speedMmPerSecond: Long,
) {
    init {
        // 区間長と速度は1以上、基準時刻は0以上であることを保証する
        require(segmentLengthMm >= 1) { "区間長は 1 以上である必要があります: $segmentLengthMm" }
        require(speedMmPerSecond >= 1) { "速度は 1 以上である必要があります: $speedMmPerSecond" }
        require(anchorAtMs >= 0) { "基準時刻は 0 以上である必要があります: $anchorAtMs" }
        require(traveledAtAnchorMicroMm in 0..lengthMicroMm()) { "基準時点の進捗が区間の範囲外です: $traveledAtAnchorMicroMm" }
    }

    /*
    {
      "責務": { "arrivalAtMs": "区間の終点に到達する時刻を返す" },
      "処理": ["残りの距離（マイクロメートル）を求める", "速度で残り時間を切り上げで求める", "基準時刻に足す"],
      "戻り値": { "atMs": "到達時刻（ミリ秒）" }
    }
    */
    fun arrivalAtMs(): Long {
        // 単位が揃っているので、マイクロメートルを mm/s で割るとミリ秒になる
        val remainingMicro = lengthMicroMm() - traveledAtAnchorMicroMm
        return anchorAtMs + (remainingMicro + speedMmPerSecond - 1) / speedMmPerSecond
    }

    /*
    {
      "責務": { "traveledAt": "指定時刻までに進んだ距離（mm、切り捨て）を返す" },
      "処理": ["基準時刻以降の経過時間で進んだ量を、マイクロメートルで求める", "区間長で頭打ちにし、mmに切り捨てる"],
      "引数": { "atMs": "問い合わせる時刻（基準時刻以上）" },
      "戻り値": { "traveledMm": "その時刻までの進んだ距離（mm）" },
      "エラー": { "IllegalArgumentException": "atMsが基準時刻より前" }
    }
    */
    fun traveledAt(atMs: Long): Long = traveledMicroAt(atMs) / 1000L

    /*
    {
      "責務": { "reanchor": "変更時刻で進捗を正確に確定し、新しい速度の予測を返す" },
      "処理": ["変更時刻までの進捗をマイクロメートルで求める", "その位置を新しい基準として予測を作り直す"],
      "引数": {
        "atMs": "速度を変える時刻（基準時刻以上）",
        "newSpeedMmPerSecond": "変更後の速度（1以上）"
      },
      "戻り値": { "prediction": "変更時刻を基準にした新しい予測" },
      "エラー": { "IllegalArgumentException": "時刻が基準時刻より前、または新しい速度が1未満" },
      "補足": ["進捗は切り捨てずに持ち越すため、速度を変えない再アンカーでも到達時刻はずれない"]
    }
    */
    fun reanchor(atMs: Long, newSpeedMmPerSecond: Long): TravelPrediction {
        require(newSpeedMmPerSecond >= 1) { "速度は 1 以上である必要があります: $newSpeedMmPerSecond" }
        return TravelPrediction(segmentLengthMm, atMs, traveledMicroAt(atMs), newSpeedMmPerSecond)
    }

    /*
    {
      "責務": { "traveledMicroAt": "指定時刻までの進捗をマイクロメートルで返す（区間長で頭打ち）" },
      "処理": ["経過時間×速度を足す", "区間長×1000で頭打ちにする"],
      "引数": { "atMs": "問い合わせる時刻（基準時刻以上）" },
      "戻り値": { "micro": "進捗（マイクロメートル）" },
      "エラー": { "IllegalArgumentException": "atMsが基準時刻より前" }
    }
    */
    private fun traveledMicroAt(atMs: Long): Long {
        require(atMs >= anchorAtMs) { "基準時刻より前の時刻は問い合わせできません: $atMs < $anchorAtMs" }
        // 速度[mm/s]×経過[ms]はマイクロメートルに一致する
        val moved = Math.multiplyExact(speedMmPerSecond, atMs - anchorAtMs)
        return minOf(traveledAtAnchorMicroMm + moved, lengthMicroMm())
    }

    /*
    {
      "責務": { "lengthMicroMm": "区間長をマイクロメートルで返す" },
      "処理": ["mmを1000倍する"],
      "戻り値": { "micro": "区間長（マイクロメートル）" }
    }
    */
    private fun lengthMicroMm(): Long = Math.multiplyExact(segmentLengthMm, 1000L)
}
