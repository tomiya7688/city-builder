package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId

/*
{
  "責務": { "TrafficRunner": "外側の時間の進行。世界の登録と外からの存在の一覧を比べて消えた個体を見つけ、一歩ごとに交通の世界を進める" },
  "フィールド": {
    "world": "進める交通の世界（参照のみ）",
    "clock": "論理時刻（非公開）",
    "thresholdMs": "循環とみなす停止の閾値（ミリ秒）",
    "resolver": "停止した循環ごとに列から外す個体を選ぶ方針"
  },
  "処理": [
    "世界に登録されていて、外から見えなくなった個体を消えた個体とする",
    "論理時刻を一歩進める",
    "消えた個体を渡して世界の一歩を行う",
    "停止した循環があれば、方針が選んだ個体を列から外す"
  ],
  "副作用": { "world": "一歩の結果を反映し、循環の個体を列から外す", "clock": "一歩進める" },
  "補足": ["存在の一覧に無い ID（世界に登録の無い個体）は無視する", "同じ入力は同じ結果になる"]
}
*/
final class TrafficRunner(
    private val world: TrafficWorld,
    private val clock: TrafficClock,
    private val thresholdMs: Long,
    private val resolver: GridlockResolver = GridlockResolver(),
) {
    init {
        require(thresholdMs > 0L) { "停止の閾値は正の値である必要があります: $thresholdMs" }
    }

    /*
    {
      "責務": { "stepOnce": "一歩進める。消えた個体を見つけ、交通の世界の一歩を行う" },
      "処理": [
        "登録済みの個体のうち、存在の一覧に無いものを消えた個体とする",
        "論理時刻を一歩進める",
        "交通の世界の一歩を行い、結果を返す"
      ],
      "引数": {
        "requests": "境界ごとの移動要求",
        "presentIds": "この一歩で世界に存在する個体のID",
        "signalGreen": "境界ID → 信号が通行を許すか"
      },
      "戻り値": { "outcome": "論理時刻・消えた個体・一歩の結果・循環を解くために列から外した個体" },
      "副作用": { "world": "一歩の結果を反映する", "clock": "一歩進める" },
      "エラー": { "IllegalArgumentException": "論理時刻が溢れた、世界の一歩の検査が失敗した" }
    }
    */
    fun stepOnce(
        requests: List<MoveRequest>,
        presentIds: Set<EntityId>,
        signalGreen: (BoundaryId) -> Boolean,
    ): TrafficRunOutcome {
        val vanished = world.trackedIds().filterNot { presentIds.contains(it) }.toSet()
        val nowMs = clock.advance()
        val result = world.tick(requests, vanished, signalGreen, nowMs, thresholdMs)
        val victims = resolver.victims(result.gridlocks, world.waitingEntries())
        val released = world.releaseFromQueue(victims, nowMs)
        return TrafficRunOutcome(nowMs, vanished, result, released)
    }
}

/*
{
  "責務": { "TrafficRunOutcome": "外側の一歩の結果を運ぶ" },
  "フィールド": {
    "nowMs": "一歩の論理時刻（ミリ秒）",
    "vanished": "この一歩で消えたと判定した個体",
    "result": "交通の世界の一歩の結果",
    "released": "停止した循環を解くため、列から外した個体"
  },
  "副作用": { "なし": "値のみ" }
}
*/
final data class TrafficRunOutcome(
    val nowMs: Long,
    val vanished: Set<EntityId>,
    val result: TrafficStepResult,
    val released: Set<EntityId>,
)
