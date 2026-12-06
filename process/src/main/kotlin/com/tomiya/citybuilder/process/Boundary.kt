package com.tomiya.citybuilder.process

/*
{
  "責務": { "Boundary": "ある区間から次の区間へ入る境界と、必要な競合領域を表す" },
  "フィールド": {
    "id": "境界の識別子",
    "from": "出発区間",
    "to": "進入先の区間",
    "conflictZone": "進入時に排他が必要な競合領域。不要ならnull"
  },
  "処理": ["出発と進入先が別の区間か検査する"],
  "エラー": { "IllegalArgumentException": "出発と進入先が同じ区間" },
  "補足": ["信号や容量の判定はこの値の外（後続の処理）で行う", "有向で、逆方向は別の境界として定義する"]
}
*/
final data class Boundary(
    val id: BoundaryId,
    val from: SegmentId,
    val to: SegmentId,
    val conflictZone: ConflictZoneId?,
) {
    init {
        // 同じ区間への自己ループは進路を表さないため拒否する
        require(from != to) { "境界の出発と進入先が同じです: ${from.raw}" }
    }
}
