package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId

/*
{
  "責務": { "MoveRequest": "同じ境界へ進入を求めるID集合の一回分の要求を表す" },
  "フィールド": {
    "requestId": "要求の一意な番号（0以上）",
    "entityIds": "対象IDの集合（空でない。重複は集合のため起きない）",
    "boundary": "進入する境界。出発区間が所有区間の照合先になる",
    "requestedAtMs": "要求を出した論理時刻（ミリ秒、0以上）",
    "expectedRevision": "要求元が期待した個体の版"
  },
  "処理": ["空の対象集合と負の値を拒否する"],
  "エラー": { "IllegalArgumentException": "対象が空、requestIdや時刻・版が負" },
  "補足": ["経路の版は後続の経路探索の対象（#67 以降の経路処理）で扱う"]
}
*/
final class MoveRequest(
    val requestId: Long,
    entityIds: Set<EntityId>,
    val boundary: Boundary,
    val requestedAtMs: Long,
    val expectedRevision: Long,
) {
    // 呼び出し側の集合を共有しないよう複製して持つ
    val entityIds: Set<EntityId> = entityIds.toSet()

    init {
        // 対象が無い要求は判定する意味がないため拒否する
        require(entityIds.isNotEmpty()) { "対象IDが空の要求は作れません" }
        require(requestId >= 0 && requestedAtMs >= 0 && expectedRevision >= 0) {
            "requestId・requestedAtMs・expectedRevision は 0 以上である必要があります"
        }
    }
}
