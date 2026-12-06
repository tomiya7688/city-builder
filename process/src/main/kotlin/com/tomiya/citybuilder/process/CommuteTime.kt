package com.tomiya.citybuilder.process

/*
{
  "責務": { "CommuteTime": "住まいと職場・学校の距離から、通勤にかかる時間（時）を求める（バランスデータの移動速度を使う）" },
  "フィールド": { "unitsPerHour": "一時間に進める距離の単位数（1 以上）" },
  "処理": ["距離を移動速度で割り、端数を切り上げて時間とする"],
  "副作用": {},
  "エラー": { "IllegalArgumentException": "移動速度が 1 未満" },
  "補足": ["距離 0 の通勤は 0 時間。切り上げにより、1 単位でも移動すれば 1 時間かかる"]
}
*/
final class CommuteTime(private val unitsPerHour: Int) {
    init {
        require(unitsPerHour >= 1) { "移動速度は 1 以上である必要があります: $unitsPerHour" }
    }

    /*
    {
      "責務": { "hoursFor": "距離から通勤の時間（時）を返す" },
      "処理": ["距離を移動速度で割り、端数は切り上げる"],
      "引数": { "distanceUnits": "距離の単位数（0 以上）" },
      "戻り値": { "hours": "通勤の時間（時、0 以上）" },
      "副作用": {},
      "エラー": { "IllegalArgumentException": "距離が負、または通勤が 23 時間を超える" }
    }
    */
    fun hoursFor(distanceUnits: Int): Int {
        require(distanceUnits >= 0) { "距離は 0 以上である必要があります: $distanceUnits" }
        val hours = (distanceUnits + unitsPerHour - 1) / unitsPerHour
        require(hours <= MAX_HOURS) { "通勤が長すぎます（最大 $MAX_HOURS 時間）: $hours" }
        return hours
    }

    companion object {
        // 通勤の上限時間。一日の中で勤務が完結する前提を守るための値
        private const val MAX_HOURS = 23
    }
}
