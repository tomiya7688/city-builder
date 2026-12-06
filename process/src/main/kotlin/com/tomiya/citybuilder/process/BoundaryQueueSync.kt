package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId

/*
{
  "責務": { "BoundaryQueueSync": "境界の判定結果を待機列へ反映し、通った先頭を列から外す" },
  "フィールド": {},
  "処理": [
    "承認された個体に列の後ろの個体が無いか検査する（変更の前）",
    "容量待ち・列の後ろの待ちの個体を、待機列の末尾に入れる（まだ入っていない個体だけ、IDの昇順）",
    "承認された個体に列の後ろの個体があれば、何も変えずに拒否する",
    "無効と判定された先頭は、列から外す（列が止まらないため）"
  ],
  "副作用": { "待機列": "末尾の追加と先頭の取り出しを行う" },
  "補足": [
    "容量の確定（CapacityLedger.admit）は呼び出し側が行う。ここでは承認された個体の一覧を返すだけ",
    "同じ判定の中で列に入れた個体は、次の判定で先頭になってから通る"
  ]
}
*/
final class BoundaryQueueSync {

    /*
    {
      "責務": { "settle": "判定結果を待機列へ反映し、承認された個体（通った先頭）を返す" },
      "処理": [
        "列に入るべき待ちの個体を、IDの昇順で末尾に入れる",
        "承認された個体が列の後ろにいないか検査する",
        "承認された先頭を列から外す"
      ],
      "引数": {
        "boundary": "判定した境界（出発区間から待ち先へ）",
        "decision": "境界の判定結果",
        "queue": "待機列の台帳",
        "nowMs": "判定の論理時刻"
      },
      "戻り値": { "admitted": "承認された個体の一覧（IDの昇順）" },
      "副作用": { "queue": "待機列の末尾の追加と先頭の取り出し" },
      "エラー": { "IllegalArgumentException": "承認された個体が列の後ろにいる" }
    }
    */
    fun settle(boundary: Boundary, decision: MoveDecision, queue: WaitingLedger, nowMs: Long): List<EntityId> {
        val from = boundary.from
        val headBefore = queue.headOf(from)
        // 変更の前に検査する。列の後ろの個体が承認されていれば、何も変えずに拒否する
        require(decision.allowed.all { !queue.contains(it) || it == headBefore }) { "承認された個体が待機列の後ろにいます" }
        decision.waiting.filter { (_, reason) -> reason == WaitReason.CAPACITY_FULL || reason == WaitReason.QUEUE_BEHIND }
            .keys.sortedBy { it.raw }
            .forEach { id -> if (!queue.contains(id)) queue.enqueue(from, id, boundary.to, nowMs) }
        // 先頭が承認されたか、世界から無効になった時は列から外す（残すと後ろの個体が永久に止まる）
        if (headBefore != null && (headBefore in decision.allowed || headBefore in decision.invalid)) {
            queue.popHead(from, nowMs)
        }
        return decision.allowed.sortedBy { it.raw }
    }
}
