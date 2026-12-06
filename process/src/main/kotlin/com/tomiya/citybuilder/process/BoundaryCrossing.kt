package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId

/*
{
  "責務": { "BoundaryCrossing": "一回の境界の通行を、判定・待機列の反映・容量の確定・所属の更新として一つにまとめる" },
  "フィールド": {
    "resolver": "境界の判定を行う判定器（状態を持たない）",
    "sync": "判定結果を待機列へ反映する同期器（状態を持たない）"
  },
  "処理": [
    "判定の入力（所属・容量・待機列・信号）で、対象IDを判定する",
    "承認された数を容量台帳へ確定する（失敗すれば何も変えない）",
    "待機列へ判定結果を反映し、通った先頭を列から外す",
    "承認された個体を待ち先の区間へ移し、待機の個体の状態を更新する"
  ],
  "副作用": { "ledger": "承認数の確定で占有が増える", "queue": "待機列の追加と取り出し" },
  "補足": [
    "承認された個体の出発区間の占有は、来た時に計上済みとし、ここでは変えない",
    "判定・確定・反映の順。判定は副作用なし、確定は失敗しうる検査を先に行い、反映は確定の後に行う"
  ]
}
*/
final class BoundaryCrossing {
    private val resolver = BoundaryResolver()
    private val sync = BoundaryQueueSync()

    /*
    {
      "責務": { "cross": "境界の一回の通行を行い、所属の更新と判定の結果を返す" },
      "処理": [
        "判定器で対象IDを判定する（待機列を渡す）",
        "承認された数を容量台帳へ確定する",
        "待機列へ反映し、承認された個体の一覧を得る",
        "承認された個体を待ち先の区間・動いた状態へ、状態が変わる個体を待機の状態へ更新する"
      ],
      "引数": {
        "request": "移動要求",
        "placements": "対象IDの現在の所属（読み取り用）",
        "ledger": "容量台帳（承認数の確定に使う）",
        "queue": "待機列の台帳",
        "signalGreen": "進入側の信号が通行を許すか",
        "nowMs": "判定の論理時刻",
        "enteredZones": "個体 → 出発区間に入った時の競合領域（無ければnull。出発区間の占有の解放に使う）"
      },
      "戻り値": {
        "result": "判定結果と、所属を変えた個体の新しい所属の写し"
      },
      "副作用": { "ledger": "承認数の占有を増やし、承認された個体の出発区間の占有を解放する", "queue": "待機列を更新する" },
      "エラー": { "IllegalArgumentException": "容量の確定や待機列の反映で不整合が見つかった（判定の入力が不正）" }
    }
    */
    fun cross(
        request: MoveRequest,
        placements: Map<EntityId, EntityPlacement>,
        ledger: CapacityLedger,
        queue: WaitingLedger,
        signalGreen: Boolean,
        nowMs: Long,
        enteredZones: Map<EntityId, ConflictZoneId?> = emptyMap(),
    ): CrossingResult {
        val decision = resolver.decide(request, placements, ledger, signalGreen, queue)
        // 確定は失敗しうる検査を先に行う。ここで失敗すれば、容量も待機列も変わらない
        if (decision.allowed.isNotEmpty()) ledger.admit(request.boundary, decision.allowed.size)
        // 承認された個体は出発区間を出るので、出発区間の占有を解放する（入った時の競合領域で）
        for (id in decision.allowed.sortedBy { it.raw }) {
            ledger.leave(request.boundary.from, enteredZones[id], 1)
        }
        val admitted = sync.settle(request.boundary, decision, queue, nowMs)
        val moved = admitted.associateWith { id ->
            val before = placements.getValue(id)
            EntityPlacement(request.boundary.to, MoveState.ON_SEGMENT, before.revision + 1)
        }
        val transitioned = decision.transition.mapValues { (id, state) ->
            val before = placements.getValue(id)
            EntityPlacement(before.segment, state, before.revision + 1)
        }
        val entered = decision.allowed.associateWith { request.boundary.conflictZone }
        return CrossingResult(decision, moved + transitioned, entered)
    }
}

/*
{
  "責務": { "CrossingResult": "一回の境界の通行の結果（判定と、所属を変えた個体の新しい所属）" },
  "フィールド": {
    "decision": "境界の判定結果",
    "entered": "承認された個体 → 待ち先に入った時の競合領域",
    "updates": "所属を変えた個体 → 新しい所属（承認された個体は待ち先の区間へ、状態が変わる個体は待機の状態へ）"
  }
}
*/
final data class CrossingResult(
    val decision: MoveDecision,
    val updates: Map<EntityId, EntityPlacement>,
    val entered: Map<EntityId, ConflictZoneId?>,
)
