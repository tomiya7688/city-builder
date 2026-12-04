package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId
import com.tomiya.citybuilder.shared.EntityRecord
import com.tomiya.citybuilder.shared.EventRecord
import com.tomiya.citybuilder.shared.WorldSnapshot

/*
{
  "責務": { "WorldSnapshotter": "論理時刻・集団登録・イベントキューの三つを、セーブ用の値へ書き出し、そこから復元する" },
  "フィールド": {},
  "処理": [
    "時刻・個体・イベントキューを読み取って保存用の値を作る",
    "保存用の値から三つの状態を作り直す",
    "復元後に派生索引と正規状態の一致を検査する"
  ],
  "副作用": {},
  "補足": ["セーブ境界（イベント処理の完了点）でだけ呼ぶ", "Dataは形式変換だけを行い、ここでは保存形式を扱わない"]
}
*/
final class WorldSnapshotter {

    /*
    {
      "責務": { "capture": "現在の状態を保存用の値へ書き出す。状態は変えない" },
      "処理": [
        "個体の移動条件をID昇順で書き出す",
        "イベントキューの状態を書き出す",
        "イベントの内容が64bit整数であることを確認する"
      ],
      "引数": {
        "clock": "論理時刻",
        "registry": "集団登録（正規状態）",
        "queue": "イベントキュー"
      },
      "戻り値": { "snapshot": "保存用の値" },
      "エラー": { "IllegalArgumentException": "イベントの内容が64bit整数でない" }
    }
    */
    fun capture(clock: SimulationClock, registry: GroupRegistry, queue: EventQueue): WorldSnapshot {
        val entities = registry.allIds().sortedBy { it.raw }.map { id ->
            val key = registry.keyOf(id) ?: throw IllegalStateException("正規状態に無い個体があります: ${id.raw}")
            EntityRecord(id.raw, key.segmentId, key.nextBoundaryId, key.travelModelRevision)
        }
        val state = queue.exportState()
        return WorldSnapshot(
            tick = clock.tick,
            entities = entities,
            nextSequence = state.nextSequence,
            lastPopped = state.lastPopped?.let { toRecord(it) },
            instantPopCount = state.eventsAtLastInstant,
            events = state.events.map { toRecord(it) },
        )
    }

    /*
    {
      "責務": { "restore": "保存用の値から時刻・集団登録・イベントキューを作り直す" },
      "処理": [
        "個体を登録して集団登録を作る",
        "イベントを復元する",
        "時刻を設定する",
        "集団登録と正規状態の一致を検査する"
      ],
      "引数": { "snapshot": "保存用の値" },
      "戻り値": { "world": "復元された時刻・集団登録・イベントキュー" },
      "エラー": { "IllegalArgumentException": "個体IDの重複、イベントの矛盾、時刻の不整合" }
    }
    */
    fun restore(snapshot: WorldSnapshot): RestoredWorld {
        val clock = SimulationClock(snapshot.tick)
        val registry = GroupRegistry()
        snapshot.entities.forEach { record ->
            registry.register(EntityId(record.id), GroupKey(record.segmentId, record.nextBoundaryId, record.travelModelRevision))
        }
        // 保存値の各個体が、復元後の登録に同じ移動条件で入っているか確かめる（個体の欠落・取り違えを拒否）
        snapshot.entities.forEach { record ->
            val restoredKey = registry.keyOf(EntityId(record.id))
            check(restoredKey == GroupKey(record.segmentId, record.nextBoundaryId, record.travelModelRevision)) {
                "復元した個体の移動条件が保存値と一致しません: ${record.id}"
            }
        }
        check(registry.allIds().size == snapshot.entities.size) { "復元した個体の数が保存値と一致しません" }
        // 未取出しのイベントは現在時刻以降、直前に取り出したイベントは現在時刻以前でなければ時刻が逆行する
        require(snapshot.events.all { it.scheduledAtMs >= snapshot.tick }) { "時刻が現在時刻より前の予約があります" }
        require(snapshot.lastPopped?.let { it.scheduledAtMs <= snapshot.tick } ?: true) { "直前の取り出しが現在時刻より後です" }
        val queue = EventQueue.fromState(
            EventQueueState(
                events = snapshot.events.map { toEvent(it) },
                nextSequence = snapshot.nextSequence,
                lastPopped = snapshot.lastPopped?.let { toEvent(it) },
                eventsAtLastInstant = snapshot.instantPopCount,
            ),
        )
        return RestoredWorld(clock, registry, queue)
    }

    // 復元した三つの状態をまとめて返す値
    final data class RestoredWorld(val clock: SimulationClock, val registry: GroupRegistry, val queue: EventQueue)

    // イベントを保存用の値へ変換する（内容は64bit整数に限る）
    private fun toRecord(event: ScheduledEvent): EventRecord {
        val payload = event.payload as? Long ?: throw IllegalArgumentException("保存できるのは64bit整数の内容だけです")
        return EventRecord(event.scheduledAtMs, event.microRound, event.phase.order, event.stableSequence, payload)
    }

    // 保存用の値からイベントを作り直す
    private fun toEvent(record: EventRecord): ScheduledEvent {
        val phase = EventPhase.entries.firstOrNull { it.order == record.phaseOrder }
            ?: throw IllegalArgumentException("未知の位相です: ${record.phaseOrder}")
        return ScheduledEvent(record.scheduledAtMs, record.microRound, phase, record.stableSequence, record.payload)
    }
}
