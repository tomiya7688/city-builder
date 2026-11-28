package com.tomiya.citybuilder.process

/*
{
  "責務": { "ConflictZoneId": "横断者と車など、同時に占有してはならない競合領域を識別する値" },
  "フィールド": { "raw": "競合領域の安定した番号（0以上）" },
  "処理": ["負の値を拒否する", "番号を保持する"],
  "エラー": { "IllegalArgumentException": "rawが負" }
}
*/
@JvmInline
value class ConflictZoneId(val raw: Long) {
    init {
        // 負の番号は未割当を表すため使わない
        require(raw >= 0) { "ConflictZoneId は 0 以上である必要があります: $raw" }
    }
}
