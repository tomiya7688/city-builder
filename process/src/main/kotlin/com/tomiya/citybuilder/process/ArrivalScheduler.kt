package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId

/*
{
  "責務": { "ArrivalScheduler": "個体ごとに到達予約を一つだけ持ち、速度変更時に旧予約を取り消して新予約を入れる" },
  "フィールド": {
    "queue": "到達予約を入れる論理時刻のイベントキュー（共有の参照）",
    "entries": "個体ID → 現在の予測と、そのイベントの取消し識別子（非公開）"
  },
  "処理": [
    "個体の到達予約を登録する",
    "速度変更時に、旧予約を取り消し、変更時刻を基準とした新予約を入れる",
    "次の到達を取り出し、その個体の予約を外す"
  ],
  "副作用": { "queue": "予約の追加・取消しを行う", "entries": "予約の登録・更新・削除を行う" },
  "エラー": {
    "IllegalArgumentException": "既に予約済みの個体の二重登録、未登録の個体の再アンカー"
  },
  "補足": ["取り消した予約は取り出されず、誤った到達を起こさない", "1個体につき有効な予約は必ず一つ"]
}
*/
final class ArrivalScheduler(private val queue: EventQueue) {
    // 個体ごとの現在の予測と、そのイベントを取り消すための識別子
    private val entries = HashMap<EntityId, Entry>()

    // 予測とイベント識別子の組。外部へは公開しない
    private final data class Entry(val prediction: TravelPrediction, val token: EventToken)

    /*
    {
      "責務": { "start": "個体の到達予約を登録する" },
      "処理": ["二重登録でないか検査する", "到達時刻に到達イベントを予約する", "予測と識別子を保存する"],
      "引数": { "id": "個体ID", "prediction": "最初の予測" },
      "副作用": { "queue": "到達イベントを追加する", "entries": "個体を登録する" },
      "エラー": { "IllegalArgumentException": "個体が既に予約済み、または到達時刻が過去" }
    }
    */
    fun start(id: EntityId, prediction: TravelPrediction) {
        require(!entries.containsKey(id)) { "既に予約済みの個体です: ${id.raw}" }
        val token = queue.schedule(prediction.arrivalAtMs(), 0, EventPhase.MOVE_COMPLETE, id)
        entries[id] = Entry(prediction, token)
    }

    /*
    {
      "責務": { "reanchor": "速度変更時刻で予測を作り直し、旧予約を取り消して新予約を入れる" },
      "処理": [
        "個体が予約済みか検査する",
        "旧予約を取り消す",
        "変更時刻を基準にした新しい予測を作る",
        "新しい到達時刻に予約する"
      ],
      "引数": {
        "id": "速度が変わる個体ID",
        "atMs": "速度が変わる論理時刻",
        "newSpeedMmPerSecond": "変更後の速度"
      },
      "戻り値": { "arrivalAtMs": "新しい到達時刻" },
      "副作用": { "queue": "旧予約を取り消し、新予約を追加する", "entries": "予測と識別子を更新する" },
      "エラー": { "IllegalArgumentException": "個体が予約されていない、または時刻が基準より前" }
    }
    */
    fun reanchor(id: EntityId, atMs: Long, newSpeedMmPerSecond: Long): Long {
        val current = entries[id] ?: throw IllegalArgumentException("予約されていない個体です: ${id.raw}")
        // 既に到達が取り出されていれば、取り消す予約が無いので再アンカーできない（何も変えない）
        check(queue.isPending(current.token)) { "到達済みの予約は再アンカーできません: ${id.raw}" }
        // 先に新しい予測を作る（ここで失敗しても何も変わらない）
        val next = current.prediction.reanchor(atMs, newSpeedMmPerSecond)
        val token = queue.schedule(next.arrivalAtMs(), 0, EventPhase.MOVE_COMPLETE, id)
        // 旧い予約は保留中であることを確かめてあるので、取り消せる
        check(queue.cancel(current.token)) { "旧予約を取り消せませんでした: ${id.raw}" }
        entries[id] = Entry(next, token)
        return next.arrivalAtMs()
    }

    /*
    {
      "責務": { "popNextArrival": "先頭が到達予約なら、その個体を取り出して予約を外す" },
      "処理": ["先頭のイベントを見る", "到達予約でなければ何もせず null を返す", "到達予約なら取り出し、個体の予約を外す"],
      "戻り値": { "arrival": "到達した個体IDと到達時刻の組。無ければnull" },
      "副作用": { "queue": "イベントを一つ取り出す", "entries": "到達した個体の予約を外す" }
    }
    */
    fun popNextArrival(): Pair<EntityId, Long>? {
        // 先頭が別の種類のイベント（建物の完成など）なら取り出さない。呼び出し側は種類ごとに振り分けて取り出す
        val head = queue.peekNext() ?: return null
        val id = head.payload as? EntityId ?: return null
        queue.popNext()
        entries.remove(id)
        return id to head.scheduledAtMs
    }

    /*
    {
      "責務": { "cancel": "個体の到達予約を取り消して外す（経路の変更で旧い到達を使わないため）" },
      "処理": ["予約の有無を確認する", "キューの予約を取り消す", "個体の予約を外す"],
      "引数": { "id": "個体ID" },
      "戻り値": { "canceled": "予約を取り消したらtrue。予約が無ければfalse" },
      "副作用": { "queue": "予約を取り消す", "entries": "個体の予約を外す" }
    }
    */
    fun cancel(id: EntityId): Boolean {
        val current = entries.remove(id) ?: return false
        return queue.cancel(current.token)
    }

    /*
    {
      "責務": { "exportArrivals": "保留中の到達予約を、個体ID順の値として返す（保存用）" },
      "処理": ["予約を個体ID順に並べ、予測と予約の順序番号を取り出す"],
      "戻り値": { "arrivals": "到達予約の一覧" }
    }
    */
    fun exportArrivals(): List<ArrivalState> =
        entries.entries.sortedBy { it.key.raw }.map { ArrivalState(it.key, it.value.prediction, it.value.token.raw) }

    /*
    {
      "責務": { "restoreArrivals": "保存された到達予約を、空の予約表へ戻す（保留中の予約だけを受け入れる）" },
      "処理": ["予約表が空であることを確かめる", "各予約の順序番号が保留中のイベントか確かめる", "予約を登録する"],
      "引数": { "arrivals": "保存された到達予約" },
      "副作用": { "entries": "予約を登録する" },
      "エラー": { "IllegalArgumentException": "予約表が空でない、保留中でない予約、同じ個体の二重の予約" }
    }
    */
    fun restoreArrivals(arrivals: List<ArrivalState>) {
        require(entries.isEmpty()) { "到達予約が空ではありません" }
        for (arrival in arrivals) {
            val token = EventToken(arrival.sequence)
            require(queue.isPending(token)) { "保留中でない到達予約があります: ${arrival.entity.raw}" }
            require(arrival.entity !in entries) { "同じ個体の到達予約が二つあります: ${arrival.entity.raw}" }
            entries[arrival.entity] = Entry(arrival.prediction, token)
        }
    }

    /*
    {
      "責務": { "ArrivalState": "保存用の到達予約一件（個体・予測・予約の順序番号）" },
      "フィールド": { "entity": "個体ID", "prediction": "到達の予測", "sequence": "予約の順序番号" }
    }
    */
    final data class ArrivalState(val entity: EntityId, val prediction: TravelPrediction, val sequence: Long)

    /*
    {
      "責務": { "predictionOf": "個体の現在の予測を返す" },
      "処理": ["予約の一覧から引く"],
      "引数": { "id": "個体ID" },
      "戻り値": { "prediction": "現在の予測。予約が無ければnull" }
    }
    */
    fun predictionOf(id: EntityId): TravelPrediction? = entries[id]?.prediction

    /*
    {
      "責務": { "trackedCount": "予約中の個体数を返す" },
      "処理": ["予約一覧の件数を返す"],
      "戻り値": { "count": "予約中の個体数" }
    }
    */
    fun trackedCount(): Int = entries.size
}
