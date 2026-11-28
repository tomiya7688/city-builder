package com.tomiya.citybuilder.process

/*
{
  "責務": { "GroupId": "派生索引としての集団を一時的に識別する値" },
  "フィールド": { "raw": "Process内で採番された集団番号（1以上）" },
  "処理": ["0以下を拒否する", "番号を保持する"],
  "エラー": { "IllegalArgumentException": "rawが1未満" },
  "補足": ["永続的な同一性を要求しない", "保存時には再構築できる前提で扱う"]
}
*/
@JvmInline
value class GroupId(val raw: Long) {
    init {
        // 集団番号は1から採番し、0を未割当の意味に残す
        require(raw >= 1) { "GroupId は 1 以上である必要があります: $raw" }
    }
}
