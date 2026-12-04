package com.tomiya.citybuilder.process

/*
{
  "責務": { "TripRoute": "個体が目的区間へ向かう経路と、その版を表す" },
  "フィールド": {
    "destination": "目的区間",
    "revision": "経路の版（再探索のたびに増える）",
    "boundaries": "通る境界の列。経路が無い場合はnull（個体は残し、待機扱い）"
  },
  "処理": ["値を保持する"],
  "エラー": { "IllegalArgumentException": "版が0未満" },
  "補足": ["経路が無い状態でもIDは消さない（TRAFFIC_VERTICAL_SLICE §2 の RouteWaiting）"]
}
*/
final data class TripRoute(
    val destination: SegmentId,
    val revision: Long,
    private val given: List<Boundary>?,
) {
    // 呼び出し側の可変なリストを共有しないよう、複製して持つ
    val boundaries: List<Boundary>? = given?.toList()

    init {
        // 版は0から始まり、負にならない
        require(revision >= 0) { "経路の版は 0 以上である必要があります: $revision" }
    }
}
