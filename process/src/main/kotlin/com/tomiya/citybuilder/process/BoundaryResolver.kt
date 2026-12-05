package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId

/*
{
  "責務": { "BoundaryResolver": "一回の要求について、信号・容量・競合・State・版から対象IDの結果を決める（副作用なし）" },
  "フィールド": {},
  "処理": [
    "対象IDを昇順に並べ、決定的な順序にする",
    "存在・所属・版を検査し、矛盾するIDをInvalidにする",
    "境界の手前にいないIDはTransitionにする",
    "信号・競合領域を確認し、満たさなければWaitにする",
    "残りの空き数の範囲で承認し、超えた分はCapacityFullで待機させる"
  ],
  "副作用": {},
  "補足": ["容量は変更しない。承認されたIDの確定はCapacityLedgerとStateの更新で行う", "同じ入力は同じ結果になる"]
}
*/
final class BoundaryResolver {

    /*
    {
      "責務": { "decide": "要求の対象IDをAllowed・Transition・Wait・Invalidに振り分ける" },
      "処理": [
        "対象IDを昇順に処理する",
        "個体の所属・版を検査する",
        "State不一致はTransitionにする",
        "信号と競合領域を検査する",
        "残りの空き数の範囲で承認する"
      ],
      "引数": {
        "request": "判定する要求",
        "placements": "対象IDの現在の所属・State・版の読み取り用の写し",
        "ledger": "容量と競合の現在値を問い合わせる台帳",
        "signalGreen": "進入側の信号が通行を許すか",
        "queue": "出発区間の待機列（無ければnull。先頭以外は通さない）"
      },
      "戻り値": { "decision": "相互排他な四つの集合を持つ判定結果" },
      "補足": ["同一の入力では常に同一の結果になる", "台帳は読み取りだけに使う"]
    }
    */
    fun decide(
        request: MoveRequest,
        placements: Map<EntityId, EntityPlacement>,
        ledger: CapacityLedger,
        signalGreen: Boolean,
        queue: WaitingLedger? = null,
    ): MoveDecision {
        val boundary = request.boundary
        val allowed = HashSet<EntityId>()
        val transition = HashMap<EntityId, MoveState>()
        val waiting = HashMap<EntityId, WaitReason>()
        val invalid = HashMap<EntityId, String>()
        // 承認できる残りの数。承認するたびに減らし、競合の同時承認を防ぐ
        var quota = ledger.freeSlots(boundary.to)
        // 決定的な順序にするため、IDの昇順で処理する
        request.entityIds.sortedBy { it.raw }.forEach { id ->
            val placement = placements[id]
            when {
                placement == null -> invalid[id] = "存在しないID"
                placement.segment != boundary.from -> invalid[id] = "所属区間が境界の出発区間と一致しない"
                placement.revision != request.expectedRevision -> invalid[id] = "古い版の要求"
                placement.state == MoveState.ON_SEGMENT -> transition[id] = MoveState.WAITING_AT_BOUNDARY
                !signalGreen -> waiting[id] = WaitReason.SIGNAL_RED
                !ledger.isZoneOpenFor(boundary) -> waiting[id] = WaitReason.CONFLICT_ZONE_BUSY
                blockedByQueue(queue, boundary.from, id) -> waiting[id] = WaitReason.QUEUE_BEHIND
                quota <= 0 -> waiting[id] = WaitReason.CAPACITY_FULL
                else -> {
                    allowed.add(id)
                    quota--
                }
            }
        }
        return MoveDecision(request.entityIds, allowed, transition, waiting, invalid)
    }

    /*
    {
      "責務": { "blockedByQueue": "待機列があり、その先頭でない個体は通さないことを返す" },
      "処理": ["列が無ければ通す", "列の先頭が無ければ通す", "先頭と同じ個体なら通す", "それ以外は通さない"],
      "引数": {
        "queue": "出発区間の待機列（無ければnull）",
        "segment": "出発区間",
        "id": "判定する個体"
      },
      "戻り値": { "blocked": "列の後ろで待つべきならtrue" }
    }
    */
    private fun blockedByQueue(queue: WaitingLedger?, segment: SegmentId, id: EntityId): Boolean {
        if (queue == null) return false
        val head = queue.headOf(segment) ?: return false
        return head != id
    }
}
