package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId

/*
{
  "責務": { "WaitingLedger": "区間ごとの待機列を持ち、先頭が待つ先と停止の時刻を循環検出へ渡す" },
  "フィールド": {
    "graph": "区間の存在を検査する交通グラフ（参照のみ）",
    "queues": "区間 → 待機列（先頭が最も早く進める。非公開）",
    "headSince": "区間 → 現在の先頭が先頭になった時刻（非公開）",
    "waiting": "待機中の個体 → 待機している区間（重複登録を防ぐ。非公開）"
  },
  "処理": [
    "個体を区間の待機列の末尾に入れる",
    "先頭を取り出し、次の先頭の停止時刻を更新する",
    "先頭の待ちの辺と停止の時刻を循環検出の入力として写す",
    "循環検出を実行する"
  ],
  "副作用": { "queues": "追加・取り出しで変わる", "headSince": "先頭が変わる時に更新する", "waiting": "追加・取り出しで変わる" },
  "エラー": {
    "IllegalArgumentException": "未知の区間・待ち先、同じ個体の二重待機、空の待機列からの取り出し、時刻の逆転"
  },
  "補足": [
    "待機列の先頭だけが待ちの辺を持つ（列の後ろは見ない。TRAFFIC_VERTICAL_SLICE §6.1）",
    "空きの有無は見ない。取り出すかどうかは移動の層が決める",
    "単一スレッドで使う前提"
  ]
}
*/
final class WaitingLedger(private val graph: TrafficGraph) {
    // 区間ごとの待機列
    private val queues = HashMap<SegmentId, ArrayDeque<Waiter>>()
    // 区間ごとの現在の先頭が先頭になった時刻
    private val headSince = HashMap<SegmentId, Long>()
    // 待機中の個体と、待機している区間
    private val waiting = HashMap<EntityId, SegmentId>()

    // 待機列の一人分。外部へは公開しない
    private final data class Waiter(val id: EntityId, val target: SegmentId, val sinceMs: Long)

    /*
    {
      "責務": { "WaitingEntry": "待機列の一人分を保存用に表す（区間・個体・待ち先・待ち始め・先頭の停止時刻）" },
      "フィールド": {
        "segment": "待つ列の区間",
        "id": "待つ個体",
        "target": "待ち先の区間",
        "sinceMs": "待ち始めた時刻",
        "headSinceMs": "列の先頭が最後に進んだ時刻"
      }
    }
    */
    final data class WaitingEntry(val segment: SegmentId, val id: EntityId, val target: SegmentId, val sinceMs: Long, val headSinceMs: Long)

    /*
    {
      "責務": { "enqueue": "個体を区間の待機列の末尾に入れ、空の列なら先頭の停止時刻を記録する" },
      "処理": [
        "区間と待ち先がグラフにあるか検査する",
        "個体が既に待機していないか検査する",
        "列の末尾に入れる",
        "列が空だった場合は先頭の時刻を記録する"
      ],
      "引数": {
        "segment": "待つ列の区間",
        "id": "待つ個体",
        "target": "個体が空きを待つ先の区間",
        "atMs": "待ち始めた論理時刻"
      },
      "副作用": { "queues": "末尾に追加する", "headSince": "空の列への追加なら記録する", "waiting": "個体を登録する" },
      "エラー": { "IllegalArgumentException": "未知の区間、個体の二重待機" }
    }
    */
    fun enqueue(segment: SegmentId, id: EntityId, target: SegmentId, atMs: Long) {
        require(graph.segment(segment) != null) { "未知の区間です: ${segment.raw}" }
        require(graph.segment(target) != null) { "未知の待ち先です: ${target.raw}" }
        require(!waiting.containsKey(id)) { "既に待機中の個体です: ${id.raw}" }
        val last = queues[segment]?.lastOrNull()
        require(last == null || atMs >= last.sinceMs) { "待ち始めが列の末尾より前です: $atMs < ${last?.sinceMs}" }
        val queue = queues.getOrPut(segment) { ArrayDeque() }
        if (queue.isEmpty()) headSince[segment] = atMs
        queue.addLast(Waiter(id, target, atMs))
        waiting[id] = segment
    }

    /*
    {
      "責務": { "popHead": "待機列の先頭を取り出し、次の先頭の停止時刻を記録する" },
      "処理": [
        "列が空でないか検査する",
        "先頭を取り出す",
        "次の先頭があれば、その時刻を停止の時刻として記録する。無ければ記録を消す"
      ],
      "引数": {
        "segment": "取り出す列の区間",
        "atMs": "先頭が進んだ論理時刻"
      },
      "戻り値": { "id": "取り出した個体" },
      "副作用": { "queues": "先頭を取り除く", "headSince": "次の先頭の時刻を更新する", "waiting": "個体の登録を外す" },
      "エラー": { "IllegalArgumentException": "空の待機列、時刻が次の先頭の待ち始めより前" }
    }
    */
    fun popHead(segment: SegmentId, atMs: Long): EntityId {
        val queue = queues[segment]
        require(queue != null && queue.isNotEmpty()) { "待機列が空です: ${segment.raw}" }
        val next = queue.elementAtOrNull(1)
        require(next == null || atMs >= next.sinceMs) { "時刻が次の先頭の待ち始めより前です: $atMs < ${next?.sinceMs}" }
        val head = queue.removeFirst()
        waiting.remove(head.id)
        if (next == null) {
            queues.remove(segment)
            headSince.remove(segment)
        } else {
            headSince[segment] = atMs
        }
        return head.id
    }

    /*
    {
      "責務": { "headOf": "区間の待機列の先頭の個体を返す（列が空なら無し）" },
      "処理": ["列の先頭の個体を返す"],
      "引数": { "segment": "対象の区間" },
      "戻り値": { "id": "先頭の個体（無ければnull）" }
    }
    */
    fun headOf(segment: SegmentId): EntityId? = queues[segment]?.firstOrNull()?.id

    /*
    {
      "責務": { "contains": "個体がどこかの待機列に入っているかを返す" },
      "処理": ["待機中の表に個体があるかを返す"],
      "引数": { "id": "対象の個体" },
      "戻り値": { "contains": "待機中ならtrue" }
    }
    */
    fun contains(id: EntityId): Boolean = waiting.containsKey(id)

    /*
    {
      "責務": { "exportWaiters": "全ての待機列を、区間の昇順と列の順のまま写す（保存用）" },
      "処理": ["区間の昇順に、列の先頭から順に一人ずつ写す", "各行に、その区間の先頭が最後に進んだ時刻を入れる"],
      "戻り値": { "entries": "待機の行の列" }
    }
    */
    fun exportWaiters(): List<WaitingEntry> =
        queues.keys.sortedBy { it.raw }.flatMap { segment ->
            val head = headSince.getValue(segment)
            queues.getValue(segment).map { WaitingEntry(segment, it.id, it.target, it.sinceMs, head) }
        }

    /*
    {
      "責務": { "restoreWaiters": "保存された待機列を、空の台帳へ列の順のまま戻す（区間・待ち先・時刻を検査する）" },
      "処理": [
        "台帳が空であることを確かめる",
        "区間と待ち先がグラフにあり、個体が二重でないことを確かめる",
        "同じ区間の行では先頭の停止時刻が揃っていることを確かめる",
        "列の順に戻す"
      ],
      "引数": { "entries": "exportWaiters が書いた行の列（列の順）" },
      "副作用": { "queues": "列を作る", "headSince": "先頭の停止時刻を戻す", "waiting": "個体を登録する" },
      "エラー": { "IllegalArgumentException": "台帳が空でない、未知の区間・待ち先、個体の二重、停止時刻の不一致" }
    }
    */
    fun restoreWaiters(entries: List<WaitingEntry>) {
        require(queues.isEmpty() && waiting.isEmpty()) { "待機列の台帳が空ではありません" }
        checkEntries(entries)
        for (entry in entries) {
            queues.getOrPut(entry.segment) { ArrayDeque() }.addLast(Waiter(entry.id, entry.target, entry.sinceMs))
            headSince[entry.segment] = entry.headSinceMs
            waiting[entry.id] = entry.segment
        }
    }

    /*
    {
      "責務": { "checkEntries": "保存された待機の行を全て検査する（台帳を変えない。途中で失敗しても台帳が中途半端にならないよう、先に全行を見る）" },
      "処理": [
        "区間と待ち先がグラフにあるか検査する",
        "個体が重複していないか検査する",
        "同じ区間の行では先頭の停止時刻が揃い、待ち始めが列の順に並んでいるか検査する",
        "先頭の停止時刻が先頭の待ち始め以降か検査する"
      ],
      "引数": { "entries": "保存された行の列（列の順）" },
      "エラー": { "IllegalArgumentException": "未知の区間・待ち先、個体の重複、停止時刻の不一致、時刻の逆転" }
    }
    */
    private fun checkEntries(entries: List<WaitingEntry>) {
        val ids = HashSet<EntityId>()
        val stall = HashMap<SegmentId, Long>()
        val lastSince = HashMap<SegmentId, Long>()
        for (entry in entries) {
            require(graph.segment(entry.segment) != null) { "未知の区間です: ${entry.segment.raw}" }
            require(graph.segment(entry.target) != null) { "未知の待ち先です: ${entry.target.raw}" }
            require(ids.add(entry.id)) { "既に待機中の個体です: ${entry.id.raw}" }
            val previousStall = stall.putIfAbsent(entry.segment, entry.headSinceMs)
            require(previousStall == null || previousStall == entry.headSinceMs) { "先頭の停止時刻が列の中で揃っていません: ${entry.segment.raw}" }
            val previousSince = lastSince[entry.segment]
            require(previousSince == null || entry.sinceMs >= previousSince) { "待ち始めが列の順に並んでいません: ${entry.segment.raw}" }
            if (previousSince == null) require(entry.headSinceMs >= entry.sinceMs) { "停止時刻が先頭の待ち始めより前です: ${entry.segment.raw}" }
            lastSince[entry.segment] = entry.sinceMs
        }
    }

    /*
    {
      "責務": { "waitsFor": "待機列の先頭が待つ先の区間を、区間ごとに返す（循環検出の入力）" },
      "処理": ["空でない列の先頭の待ち先を写す"],
      "戻り値": { "waitsFor": "区間 → 先頭が待つ先の区間" }
    }
    */
    fun waitsFor(): Map<SegmentId, SegmentId> = queues.mapValues { (_, queue) -> queue.first().target }

    /*
    {
      "責務": { "stalledSince": "待機列の先頭が最後に進んだ時刻を、区間ごとに返す（循環検出の入力）" },
      "処理": ["先頭の時刻の表を複製して返す"],
      "戻り値": { "since": "区間 → 先頭が最後に進んだ時刻" }
    }
    */
    fun stalledSince(): Map<SegmentId, Long> = headSince.toMap()

    /*
    {
      "責務": { "waitingCount": "区間の待機列の人数を返す" },
      "処理": ["列の長さを返す（列が無ければ0）"],
      "引数": { "segment": "対象の区間" },
      "戻り値": { "count": "待機の人数（0以上）" }
    }
    */
    fun waitingCount(segment: SegmentId): Int = queues[segment]?.size ?: 0

    /*
    {
      "責務": { "findGridlocks": "待機の辺と停止の時刻から、閾値以上止まった下流待ちの循環を報告する" },
      "処理": ["区間の一覧を渡して循環検出器を作る", "待ちの辺と停止の時刻を渡して検出する"],
      "引数": {
        "nowMs": "現在の論理時刻",
        "thresholdMs": "停止とみなす閾値（ミリ秒）"
      },
      "戻り値": { "gridlocks": "検出された循環の一覧" },
      "副作用": { "なし": "状態は変えない" },
      "エラー": { "IllegalArgumentException": "閾値が負、停止の時刻が現在時刻より後" }
    }
    */
    fun findGridlocks(nowMs: Long, thresholdMs: Long): List<Gridlock> =
        GridlockDetector(graph.segmentIds()).detect(waitsFor(), stalledSince(), nowMs, thresholdMs)

    /*
    {
      "責務": { "forget": "世界から消えた待機中の個体を、どの位置からでも列から外す" },
      "処理": [
        "個体が待機中か確かめる（待機中でなければ何もしない）",
        "先頭を外す場合は、次の先頭の待ち始めより前の時刻でないか検査する",
        "列から外し、先頭を外したなら次の先頭の停止時刻を更新する。空になれば記録を消す"
      ],
      "引数": {
        "id": "消えた個体",
        "atMs": "消えた論理時刻"
      },
      "戻り値": { "removed": "列から外したならtrue、待機中でなければfalse" },
      "副作用": { "queues": "個体を外す", "headSince": "先頭を外した時は次の先頭の時刻を更新する", "waiting": "個体の登録を外す" },
      "エラー": { "IllegalArgumentException": "先頭を外す時刻が次の先頭の待ち始めより前" }
    }
    */
    fun forget(id: EntityId, atMs: Long): Boolean {
        val segment = waiting[id] ?: return false
        val queue = queues.getValue(segment)
        val index = queue.indexOfFirst { it.id == id }
        val next = queue.elementAtOrNull(index + 1)
        if (index == 0 && next != null) {
            require(atMs >= next.sinceMs) { "時刻が次の先頭の待ち始めより前です: $atMs < ${next.sinceMs}" }
        }
        queue.removeAt(index)
        waiting.remove(id)
        when {
            queue.isEmpty() -> {
                queues.remove(segment)
                headSince.remove(segment)
            }
            index == 0 -> headSince[segment] = atMs
        }
        return true
    }
}
