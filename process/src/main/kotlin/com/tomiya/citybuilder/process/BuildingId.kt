package com.tomiya.citybuilder.process

/*
{
  "責務": { "BuildingId": "建物を識別する値" },
  "フィールド": { "raw": "建物の番号（1以上）" },
  "処理": ["0以下を拒否する", "番号を保持する"],
  "エラー": { "IllegalArgumentException": "rawが1未満" }
}
*/
@JvmInline
value class BuildingId(val raw: Long) {
    init {
        // 建物番号は1から始める
        require(raw >= 1) { "BuildingId は 1 以上である必要があります: $raw" }
    }
}
