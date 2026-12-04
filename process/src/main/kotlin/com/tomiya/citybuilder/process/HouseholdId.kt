package com.tomiya.citybuilder.process

/*
{
  "責務": { "HouseholdId": "世帯を識別する値" },
  "フィールド": { "raw": "世帯の番号（1以上）" },
  "処理": ["0以下を拒否する", "番号を保持する"],
  "エラー": { "IllegalArgumentException": "rawが1未満" }
}
*/
@JvmInline
value class HouseholdId(val raw: Long) {
    init {
        // 世帯番号は1から始める
        require(raw >= 1) { "HouseholdId は 1 以上である必要があります: $raw" }
    }
}
