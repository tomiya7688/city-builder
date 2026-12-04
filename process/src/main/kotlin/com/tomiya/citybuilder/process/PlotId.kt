package com.tomiya.citybuilder.process

/*
{
  "責務": { "PlotId": "敷地を識別する値" },
  "フィールド": { "raw": "敷地の番号（1以上）" },
  "処理": ["0以下を拒否する", "番号を保持する"],
  "エラー": { "IllegalArgumentException": "rawが1未満" }
}
*/
@JvmInline
value class PlotId(val raw: Long) {
    init {
        // 敷地番号は1から始める
        require(raw >= 1) { "PlotId は 1 以上である必要があります: $raw" }
    }
}
