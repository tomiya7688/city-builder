package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId

/*
{
  "責務": { "TrafficStep": "時間の一歩で、全ての境界の通行を決まった順に行い、下流待ちの循環を報告する" },
  "フィールド": {
    "crossing": "境界の一回の通行を行う処理（状態を持たない）"
  },
  "処理": [
    "境界の要求を境界IDの昇順に並べる",
    "一つずつ通行を行い、前の境界の結果の所属を次の境界の入力にする",
    "全ての通行の後に、待機列から下流待ちの循環を報告する"
  ],
  "副作用": { "ledger": "承認された個体の占有を増やす", "queue": "待機列を更新する" },
  "補足": [
    "境界の順は決定的（境界IDの昇順）。同じ入力は同じ結果になる",
    "同じ時間の一歩の中で、前の境界で移った個体は次の境界では新しい所属で判定される"
  ]
}
*/
final class TrafficStep {
    private val crossing = BoundaryCrossing()

    /*
    {
      "責務": { "run": "時間の一歩を行い、所属の更新と循環の報告を返す" },
      "処理": [
        "境界の要求を境界IDの昇順に並べ、同じ境界の要求が二つあれば拒否する",
        "作業用の所属の写しを作り、要求ごとに通行を行って写しを更新する",
        "待機列から閾値以上止まった下流待ちの循環を報告する"
      ],
      "引数": {
        "requests": "境界ごとの移動要求",
        "placements": "対象IDの現在の所属",
        "ledger": "容量台帳",
        "queue": "待機列の台帳",
        "signalGreen": "境界ID → 信号が通行を許すか",
        "nowMs": "時間の一歩の論理時刻",
        "thresholdMs": "循環とみなす停止の閾値（ミリ秒）"
      },
      "戻り値": {
        "updates": "この一歩で所属を変えた個体 → 新しい所属",
        "gridlocks": "閾値以上止まった下流待ちの循環"
      },
      "副作用": { "ledger": "承認された個体の占有を増やす", "queue": "待機列を更新する" },
      "エラー": { "IllegalArgumentException": "同じ境界の要求が重複している、通行の検査が失敗した" }
    }
    */
    fun run(
        requests: List<MoveRequest>,
        placements: Map<EntityId, EntityPlacement>,
        ledger: CapacityLedger,
        queue: WaitingLedger,
        signalGreen: (BoundaryId) -> Boolean,
        nowMs: Long,
        thresholdMs: Long,
        enteredZones: Map<EntityId, ConflictZoneId?> = emptyMap(),
    ): TrafficStepResult {
        require(requests.map { it.boundary.id }.toSet().size == requests.size) { "同じ境界の要求が重複しています" }
        val working = HashMap(placements)
        val updates = HashMap<EntityId, EntityPlacement>()
        val zones = HashMap(enteredZones)
        val entered = HashMap<EntityId, ConflictZoneId?>()
        for (request in requests.sortedBy { it.boundary.id.raw }) {
            val result = crossing.cross(request, working, ledger, queue, signalGreen(request.boundary.id), nowMs, zones)
            working.putAll(result.updates)
            updates.putAll(result.updates)
            zones.putAll(result.entered)
            entered.putAll(result.entered)
        }
        return TrafficStepResult(updates, queue.findGridlocks(nowMs, thresholdMs), entered)
    }
}

/*
{
  "責務": { "TrafficStepResult": "時間の一歩の結果（所属の更新と循環の報告）" },
  "フィールド": {
    "updates": "この一歩で所属を変えた個体 → 新しい所属",
    "gridlocks": "閾値以上止まった下流待ちの循環"
  }
}
*/
final data class TrafficStepResult(
    val updates: Map<EntityId, EntityPlacement>,
    val gridlocks: List<Gridlock>,
    val entered: Map<EntityId, ConflictZoneId?>,
)
