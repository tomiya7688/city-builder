package com.tomiya.citybuilder.process

import java.security.MessageDigest

/*
{
  "責務": { "WorldFingerprint": "正規状態（論理時刻と全IDの移動条件）から再現比較用のハッシュを作る" },
  "フィールド": {},
  "処理": [
    "論理時刻を文字列にする",
    "全IDをID順に並べ、移動条件と合わせて直列化する",
    "直列化した文字列のSHA-256を16進で返す"
  ],
  "副作用": {},
  "補足": [
    "表示範囲・内部の配列順・集団IDの採番には依存しない",
    "CB-SDD 4.x の再現比較の対象は正規状態と論理時刻"
  ]
}
*/
final class WorldFingerprint {

    /*
    {
      "責務": { "compute": "論理時刻と正規状態から16進のハッシュを返す" },
      "処理": ["論理時刻を先頭に書く", "IDを昇順に並べ、各IDの移動条件を書く", "SHA-256で要約する"],
      "引数": {
        "registry": "正規状態を持つ集団登録（読み取りのみ）",
        "tick": "論理時刻"
      },
      "戻り値": { "hex": "SHA-256の16進文字列（小文字）" },
      "副作用": {}
    }
    */
    fun compute(registry: GroupRegistry, tick: Long): String {
        val text = StringBuilder().append("tick=").append(tick).append(';')
        // 内部の登録順に依存しないよう、IDの昇順で直列化する
        registry.allIds().sortedBy { it.raw }.forEach { id ->
            val key = registry.keyOf(id)
            if (key != null) {
                text.append(id.raw).append(',')
                    .append(key.segmentId).append(',')
                    .append(key.nextBoundaryId).append(',')
                    .append(key.travelModelRevision).append(';')
            }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toString().toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
