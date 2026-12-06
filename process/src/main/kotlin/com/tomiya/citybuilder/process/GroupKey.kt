package com.tomiya.citybuilder.process

/*
{
  "責務": { "GroupKey": "同じ共有計算を適用できる移動条件の組を表す値" },
  "フィールド": {
    "segmentId": "現在所属する区間のID",
    "nextBoundaryId": "次に到達する境界のID",
    "travelModelRevision": "移動規則のrevision（規則変更で別集団にする）"
  },
  "処理": ["移動条件の3項目を保持する", "値の等価性で同一集団かを判定させる"],
  "補足": ["派生索引のキーであり、永続IDではない", "同じKeyのIDは同じ計算を共有できるが、同時到着を意味しない"]
}
*/
final data class GroupKey(
    val segmentId: Long,
    val nextBoundaryId: Long,
    val travelModelRevision: Long,
)
