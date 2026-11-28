package com.tomiya.citybuilder.shared

/*
{
  "責務": { "EntityId": "住民・車両などの個体を一意に識別するIDの値を表す" },
  "フィールド": { "raw": "0以上のID値" },
  "処理": ["負の値を拒否する", "ID値をそのまま保持する"],
  "エラー": { "IllegalArgumentException": "rawが負の値である" },
  "補足": ["処理層ではなく値の契約だけを持つ", "値クラスのためラッパーの生成コストを抑える"]
}
*/
@JvmInline
value class EntityId(val raw: Long) {
    init {
        // 負のIDは未割り当てを意味しないため、生成時点で拒否する
        require(raw >= 0) { "EntityId は 0 以上である必要があります: $raw" }
    }
}
