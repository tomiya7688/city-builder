package com.tomiya.citybuilder.process

/*
{
  "責務": { "BoundaryId": "区間から次の区間へ入る境界を識別する値" },
  "フィールド": { "raw": "境界の安定した番号（0以上）" },
  "処理": ["負の値を拒否する", "番号を保持する"],
  "エラー": { "IllegalArgumentException": "rawが負" }
}
*/
@JvmInline
value class BoundaryId(val raw: Long) {
    init {
        // 負の番号は未割当を表すため使わない
        require(raw >= 0) { "BoundaryId は 0 以上である必要があります: $raw" }
    }
}
