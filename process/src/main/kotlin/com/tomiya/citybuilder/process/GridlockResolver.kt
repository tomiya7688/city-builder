package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId

/*
{
  "責務": { "GridlockResolver": "停止した循環ごとに、列から外す一人を決める（TRAFFIC_VERTICAL_SLICE §6.9 の解消の方針）" },
  "処理": [
    "循環ごとに、循環の区間に並ぶ待ちの個体を集める",
    "停止が最も古い個体（同じなら個体IDの小さい方）を一人選ぶ",
    "選んだ個体の集合を返す（循環は一人ずつ解く）"
  ],
  "副作用": {},
  "補足": [
    "列から外すだけで、個体の所属は変えない。経路の変更は外側の責務",
    "同じ入力は同じ結果になる"
  ]
}
*/
final class GridlockResolver {

    /*
    {
      "責務": { "victims": "停止した循環ごとに外す個体を一人ずつ選び、その集合を返す" },
      "処理": [
        "循環ごとに、循環の区間の待ちの個体を探す",
        "停止が最も古い個体を選ぶ（同じなら ID の小さい方）"
      ],
      "引数": {
        "gridlocks": "停止した循環の一覧",
        "waiters": "待機列の全個体（区間・ID・目標・待ち始め）"
      },
      "戻り値": { "victims": "列から外す個体の集合" }
    }
    */
    fun victims(gridlocks: List<Gridlock>, waiters: List<WaitingLedger.WaitingEntry>): Set<EntityId> {
        val picked = HashSet<EntityId>()
        for (cycle in gridlocks) {
            val inCycle = waiters.filter { cycle.segments.contains(it.segment) }
            val oldest = inCycle.minWithOrNull(compareBy<WaitingLedger.WaitingEntry>({ it.sinceMs }, { it.id.raw })) ?: continue
            picked.add(oldest.id)
        }
        return picked
    }
}
