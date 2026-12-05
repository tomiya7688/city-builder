package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId

/*
{
  "責務": { "TrafficWorld": "交通の状態（個体の所属・容量・待機列）をまとめ、時間の一歩ごとに更新する" },
  "フィールド": {
    "graph": "区間と境界の交通グラフ（参照のみ）",
    "placements": "個体ID → 現在の所属（非公開）",
    "enteredZones": "個体ID → 今の区間に入った時の競合領域（非公開）",
    "ledger": "区間の容量台帳（非公開）",
    "queue": "境界の待機列の台帳（非公開）",
    "step": "時間の一歩を行う処理（状態を持たない）"
  },
  "処理": [
    "個体の所属を登録する",
    "時間の一歩の前に、世界から消えた個体を待機列から外し、所属を消す",
    "時間の一歩を行い、結果の所属を反映する"
  ],
  "副作用": { "placements": "登録・消去・更新する", "ledger": "通行で占有が増える", "queue": "待機列を更新する" },
  "補足": ["単一スレッドで使う前提。状態は時間の一歩ごとに決定的に変わる"]
}
*/
final class TrafficWorld(private val graph: TrafficGraph) {
    private val placements = HashMap<EntityId, EntityPlacement>()
    private val ledger = CapacityLedger(graph)
    private val queue = WaitingLedger(graph)
    private val step = TrafficStep()
    // 個体が今の区間に入った時の競合領域（占有の解放に使う）
    private val enteredZones = HashMap<EntityId, ConflictZoneId?>()

    /*
    {
      "責務": { "place": "個体の所属を登録する（既に登録済みなら拒否する）" },
      "処理": ["登録済みでないか検査する", "所属を登録する"],
      "引数": { "id": "個体ID", "placement": "初期の所属" },
      "副作用": { "placements": "個体を登録する" },
      "エラー": { "IllegalArgumentException": "既に登録済み、所属の区間がグラフに無い" }
    }
    */
    fun place(id: EntityId, placement: EntityPlacement) {
        require(!placements.containsKey(id)) { "既に登録済みの個体です: ${id.raw}" }
        require(graph.segment(placement.segment) != null) { "未知の区間です: ${placement.segment.raw}" }
        ledger.occupyWithoutZone(placement.segment, 1)
        placements[id] = placement
    }

    /*
    {
      "責務": { "trackedIds": "世界に登録されている個体のIDを返す（消えた個体の検出に使う）" },
      "処理": ["登録済みの個体IDの写しを返す"],
      "戻り値": { "ids": "登録済みの個体ID（写し）" },
      "副作用": { "なし": "読み取りのみ" }
    }
    */
    fun trackedIds(): Set<EntityId> = HashSet(placements.keys)

    /*
    {
      "責務": { "placementOf": "個体の現在の所属を返す（無ければnull）" },
      "引数": { "id": "個体ID" },
      "戻り値": { "placement": "所属（無ければnull）" }
    }
    */
    fun placementOf(id: EntityId): EntityPlacement? = placements[id]

    /*
    {
      "責務": { "tick": "世界から消えた個体を外してから、時間の一歩を行い、結果を反映する" },
      "処理": [
        "消えた個体を待機列から外し、所属を消し、占有を解放する（登録が無い個体は無視する）",
        "時間の一歩を行う",
        "一歩で変わった所属を反映する"
      ],
      "引数": {
        "requests": "境界ごとの移動要求",
        "vanished": "この一歩の前に世界から消えた個体",
        "signalGreen": "境界ID → 信号が通行を許すか",
        "nowMs": "一歩の論理時刻",
        "thresholdMs": "循環とみなす停止の閾値（ミリ秒）"
      },
      "戻り値": { "result": "一歩の結果（所属の更新と循環）" },
      "副作用": { "placements": "消去と更新を行う", "ledger": "通行で占有が増える", "queue": "待機列を更新する" },
      "エラー": { "IllegalArgumentException": "時間の一歩の検査が失敗した（状態は一部変わりうるため、呼び出し側は失敗を扱う）" }
    }
    */
    fun tick(
        requests: List<MoveRequest>,
        vanished: Set<EntityId>,
        signalGreen: (BoundaryId) -> Boolean,
        nowMs: Long,
        thresholdMs: Long,
    ): TrafficStepResult {
        for (id in vanished.sortedBy { it.raw }) {
            val before = placements.remove(id) ?: continue
            queue.forget(id, nowMs)
            ledger.leave(before.segment, enteredZones.remove(id), 1)
        }
        val result = step.run(requests, placements, ledger, queue, signalGreen, nowMs, thresholdMs, enteredZones)
        placements.putAll(result.updates)
        enteredZones.putAll(result.entered)
        return result
    }

    /*
    {
      "責務": { "releaseFromQueue": "待機列から個体を外す（所属は変えない。循環を解く時に使う）" },
      "処理": ["登録済みで待機列にいる個体だけ、列から外す"],
      "引数": { "ids": "列から外す個体", "nowMs": "論理時刻" },
      "戻り値": { "released": "実際に列から外した個体" },
      "副作用": { "queue": "列から外す" },
      "エラー": { "IllegalArgumentException": "論理時刻が列の時刻より前" }
    }
    */
    fun releaseFromQueue(ids: Set<EntityId>, nowMs: Long): Set<EntityId> {
        val released = HashSet<EntityId>()
        for (id in ids.sortedBy { it.raw }) {
            if (queue.forget(id, nowMs)) released.add(id)
        }
        return released
    }

    /*
    {
      "責務": { "waitingEntries": "待機列の全個体を返す（循環の解消の方針に使う）" },
      "処理": ["待機列の台帳の写しを返す"],
      "戻り値": { "entries": "待機列の全個体" },
      "副作用": { "なし": "読み取りのみ" }
    }
    */
    fun waitingEntries(): List<WaitingLedger.WaitingEntry> = queue.exportWaiters()

    /*
    {
      "責務": { "state": "交通の世界の状態の写し（保存用）を返す" },
      "処理": ["所属・入った競合領域は複製して返す", "占有・流れ・待機列は台帳から写す"],
      "戻り値": { "state": "交通の世界の状態" }
    }
    */
    fun state(): TrafficState = TrafficState(
        placements = HashMap(placements),
        occupancy = ledger.exportOccupancy(),
        flows = ledger.exportZoneFlows(),
        waiters = queue.exportWaiters(),
        entered = HashMap(enteredZones),
    )

    /*
    {
      "責務": { "load": "保存された状態を、空の交通の世界へ戻す（失敗時は世界を作り直すこと）" },
      "処理": [
        "世界が空であることを確かめる",
        "所属の区間と、入った競合領域の対象が所属にあることを確かめる",
        "占有と流れを台帳へ戻す",
        "待機列を戻す",
        "所属と入った競合領域を登録する"
      ],
      "引数": { "state": "戻す交通の世界の状態" },
      "副作用": { "placements": "登録する", "ledger": "占有と流れを戻す", "queue": "待機列を戻す", "enteredZones": "登録する" },
      "エラー": { "IllegalArgumentException": "世界が空でない、所属の区間が無い、入った個体に所属が無い、台帳・待機列の検査が失敗した" }
    }
    */
    fun load(state: TrafficState) {
        require(placements.isEmpty() && enteredZones.isEmpty()) { "交通の世界が空ではありません" }
        state.placements.values.forEach { require(graph.segment(it.segment) != null) { "未知の区間です: ${it.segment.raw}" } }
        require(state.entered.keys.all { state.placements.containsKey(it) }) { "所属の無い個体が入った競合領域を持っています" }
        ledger.restoreState(state.occupancy, state.flows)
        queue.restoreWaiters(state.waiters)
        placements.putAll(state.placements)
        enteredZones.putAll(state.entered)
    }
}
