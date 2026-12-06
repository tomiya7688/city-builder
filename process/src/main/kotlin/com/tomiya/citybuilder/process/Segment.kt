package com.tomiya.citybuilder.process

/*
{
  "責務": { "Segment": "有向の区間の長さと滞在容量を表し、移動時間を整数で求める" },
  "フィールド": {
    "id": "区間の識別子",
    "lengthMm": "区間の長さ（ミリメートル、1以上）",
    "capacity": "区間に同時に滞在できる最大数（1以上）"
  },
  "処理": ["長さと容量を検査する", "速度から移動時間（ミリ秒）を切り上げで求める"],
  "エラー": { "IllegalArgumentException": "長さまたは容量が1未満" },
  "補足": ["時間と距離は整数で扱い、同じ入力で同じ結果になるようにする"]
}
*/
final data class Segment(
    val id: SegmentId,
    val lengthMm: Long,
    val capacity: Int,
) {
    init {
        // 長さが0以下の区間は移動時間が定義できないため拒否する
        require(lengthMm >= 1) { "区間の長さは 1 以上である必要があります: $lengthMm" }
        // 容量0の区間は誰も入れないため、構成の誤りとして拒否する
        require(capacity >= 1) { "区間の容量は 1 以上である必要があります: $capacity" }
    }

    /*
    {
      "責務": { "travelTimeMs": "指定速度で区間を通過する時間をミリ秒の切り上げで返す" },
      "処理": ["長さ×1000を速度で割った切り上げを計算する", "オーバーフローは例外にする"],
      "引数": { "speedMmPerSecond": "移動速度（ミリメートル毎秒、1以上）" },
      "戻り値": { "timeMs": "通過に必要なミリ秒（1以上）" },
      "エラー": { "IllegalArgumentException": "速度が1未満" }
    }
    */
    fun travelTimeMs(speedMmPerSecond: Long): Long {
        require(speedMmPerSecond >= 1) { "速度は 1 以上である必要があります: $speedMmPerSecond" }
        // 距離をミリ秒換算してから、速度で切り上げ除算する（浮動小数の誤差を避ける）
        val scaled = Math.multiplyExact(lengthMm, 1000L)
        return (scaled + speedMmPerSecond - 1) / speedMmPerSecond
    }
}
