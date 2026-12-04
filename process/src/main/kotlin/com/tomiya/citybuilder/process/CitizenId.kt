package com.tomiya.citybuilder.process

/*
{
  "責務": { "CitizenId": "住民を識別する値（人口の個体ID）" },
  "フィールド": { "raw": "住民の番号（1以上）" },
  "処理": ["0以下を拒否する", "番号を保持する"],
  "エラー": { "IllegalArgumentException": "rawが1未満" },
  "補足": ["世帯の所属と人口の容量はまだ扱わない（後の段階）"]
}
*/
@JvmInline
value class CitizenId(val raw: Long) {
    init {
        // 住民番号は1から始める
        require(raw >= 1) { "CitizenId は 1 以上である必要があります: $raw" }
    }
}
