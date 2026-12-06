package com.tomiya.citybuilder.shared

/*
{
  "責務": { "CityView": "ある論理時刻の正規状態から作った、UI向けの読み取り専用の投影" },
  "フィールド": {
    "snapshotTick": "投影の基になった論理時刻",
    "visibleIds": "表示範囲に含まれるIDの集合",
    "totalCount": "論理上の全個体数（表示範囲の外も含む）"
  },
  "処理": ["表示IDが全体数を超えないことを検査する", "値を保持する"],
  "エラー": { "IllegalArgumentException": "表示数が全体数を超える、または負の値" },
  "補足": [
    "表示範囲の外のIDは消えず、totalCountに含まれる",
    "UIはこの値を変更しない。論理状態を変えてはならない"
  ]
}
*/
final data class CityView(
    val snapshotTick: Long,
    val visibleIds: Set<EntityId>,
    val totalCount: Int,
) {
    init {
        // 表示数は全体数を超えない（表示は全体の部分集合）
        require(totalCount >= 0 && visibleIds.size <= totalCount) {
            "表示数が全体数を超えています: visible=${visibleIds.size} total=$totalCount"
        }
    }

    /*
    {
      "責務": { "hiddenCount": "表示範囲の外にある個体数を返す" },
      "処理": ["全体数から表示数を引く"],
      "戻り値": { "hidden": "表示範囲の外の個体数" }
    }
    */
    fun hiddenCount(): Int = totalCount - visibleIds.size
}
