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
final class TripRoute(
    val destination: SegmentId,
    val revision: Long,
    boundariesGiven: List<Boundary>?,
) {
    // 呼び出し側の可変なリストを共有しないよう、複製して持つ（読み取り専用）
    val boundaries: List<Boundary>? = boundariesGiven?.let { java.util.Collections.unmodifiableList(it.toList()) }

    init {
        // 版は0から始まり、負にならない
        require(revision >= 0) { "経路の版は 0 以上である必要があります: $revision" }
    }

    /*
    {
      "責務": { "equals": "行き先・版・境界の列が同じかで等しいと判定する" },
      "処理": ["三つの値を比べる"],
      "引数": { "other": "比較対象" },
      "戻り値": { "same": "同じならtrue" }
    }
    */
    override fun equals(other: Any?): Boolean =
        other is TripRoute && other.destination == destination && other.revision == revision && other.boundaries == boundaries

    /*
    {
      "責務": { "hashCode": "equals と整合するハッシュ値を返す" },
      "処理": ["三つの値からハッシュを作る"],
      "戻り値": { "hash": "ハッシュ値" }
    }
    */
    override fun hashCode(): Int = listOf(destination, revision, boundaries).hashCode()
}
