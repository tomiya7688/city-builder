package com.tomiya.citybuilder.process

/*
{
  "責務": { "SegmentId": "有向の区間（歩道・横断歩道・車線など）を識別する値" },
  "フィールド": { "raw": "区間の安定した番号（0以上）" },
  "処理": ["負の値を拒否する", "番号を保持する"],
  "エラー": { "IllegalArgumentException": "rawが負" },
  "補足": ["編集で撤去した番号を別の区間に再利用しない（CB-SDD 3.2）"]
}
*/
@JvmInline
value class SegmentId(val raw: Long) {
    init {
        // 負の番号は未割当を表すため使わない
        require(raw >= 0) { "SegmentId は 0 以上である必要があります: $raw" }
    }
}
