package com.tomiya.citybuilder.process

/*
{
  "責務": { "TravelPrediction": "一つの区間上の移動について、基準時刻の進捗と速度から到達時刻を予測する不変の値" },
  "フィールド": {
    "segmentLengthMm": "区間の長さ（ミリメートル、1以上）",
    "anchorAtMs": "進捗を確定させた基準時刻（ミリ秒、0以上）",
    "traveledAtAnchorMm": "基準時刻までに進んだ距離（0以上、区間長以下）",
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
    val traveledAtAnchorMm: Long,
    val speedMmPerSecond: Long,
) {
    init {
        // 区間長と速度は1以上、基準時刻は0以上であることを保証する
        require(segmentLengthMm >= 1) { "区間長は 1 以上である必要があります: $segmentLengthMm" }
        require(speedMmPerSecond >= 1) { "速度は 1 以上である必要があります: $speedMmPerSecond" }
        require(anchorAtMs >= 0) { "基準時刻は 0 以上である必要があります: $anchorAtMs" }
        require(traveledAtAnchorMm in 0..segmentLengthMm) { "基準時点の進捗が区間の範囲外です: $traveledAtAnchorMm" }
    }

    /*
    {
      "責務": { "arrivalAtMs": "区間の終点に到達する時刻を返す" },
      "処理": ["残りの距離を求める", "速度で残り時間を切り上げで求める", "基準時刻に足す"],
      "戻り値": { "atMs": "到達時刻（ミリ秒）" }
    }
    */
    fun arrivalAtMs(): Long {
        // 残りの距離（mm）
        val remaining = segmentLengthMm - traveledAtAnchorMm
        // 残り時間をミリ秒に換算し、切り上げで求める
        val remainingMs = Math.multiplyExact(remaining, 1000L).let { (it + speedMmPerSecond - 1) / speedMmPerSecond }
        return anchorAtMs + remainingMs
    }

    /*
    {
      "責務": { "traveledAt": "指定時刻までに進んだ距離を返す（区間長で頭打ち）" },
      "処理": ["基準時刻以降の経過時間から進んだ距離を切り捨てで求める", "区間長で頭打ちにする"],
      "引数": { "atMs": "問い合わせる時刻（基準時刻以上）" },
      "戻り値": { "traveledMm": "その時刻までの進んだ距離（mm）" },
      "エラー": { "IllegalArgumentException": "atMsが基準時刻より前" }
    }
    */
    fun traveledAt(atMs: Long): Long {
        require(atMs >= anchorAtMs) { "基準時刻より前の時刻は問い合わせできません: $atMs < $anchorAtMs" }
        val elapsedMs = atMs - anchorAtMs
        val moved = traveledAtAnchorMm + Math.multiplyExact(speedMmPerSecond, elapsedMs) / 1000L
        return minOf(moved, segmentLengthMm)
    }

    /*
    {
      "責務": { "reanchor": "変更時刻で進捗を確定し、新しい速度の予測を返す" },
      "処理": ["変更時刻までの進捗を旧速度で求める", "その位置を新しい基準として予測を作り直す"],
      "引数": {
        "atMs": "速度を変える時刻（基準時刻以上）",
        "newSpeedMmPerSecond": "変更後の速度（1以上）"
      },
      "戻り値": { "prediction": "変更時刻を基準にした新しい予測" },
      "エラー": { "IllegalArgumentException": "時刻が基準時刻より前、または新しい速度が1未満" }
    }
    */
    fun reanchor(atMs: Long, newSpeedMmPerSecond: Long): TravelPrediction {
        require(newSpeedMmPerSecond >= 1) { "速度は 1 以上である必要があります: $newSpeedMmPerSecond" }
        // 旧速度で変更時刻まで進んだ位置を、新しい基準の進捗にする
        val traveled = traveledAt(atMs)
        return TravelPrediction(segmentLengthMm, atMs, traveled, newSpeedMmPerSecond)
    }
}
