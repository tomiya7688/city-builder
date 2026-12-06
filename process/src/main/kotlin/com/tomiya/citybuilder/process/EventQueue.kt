package com.tomiya.citybuilder.process

/*
{
  "責務": { "EventQueue": "論理時刻の順にイベントを安定順序で取り出す。取消しと失効の蓄積を抑える" },
  "フィールド": {
    "heap": "未取出しのイベント（取消し済みを含む）。非公開",
    "canceledSequences": "取消し済みの安定順序番号の集合（ヒープ内に残っているもの）。非公開",
    "pendingSequences": "未取出しかつ未取消しの安定順序番号の集合。非公開。取消し可否と生存件数の根拠",
    "nextSequence": "次に採番する安定順序番号",
    "lastPopped": "直前に取り出したイベント。以降はこれより前の順序の登録を拒否する",
    "eventsAtLastInstant": "直前に取り出した時刻に取り出した件数",
    "maxEventsPerInstant": "同一時刻に取り出せる上限件数。超えたら診断つきで失敗させる"
  },
  "処理": [
    "イベントを順序キーつきで登録する",
    "取消し済みでない最早のイベントを取り出す",
    "取消しを記録し、取消し済みが多くなったら再構築する",
    "直前に取り出した順序より前の登録と、同一時刻の上限超過を拒否する"
  ],
  "副作用": { "heap": "登録・取出し・再構築で変化する", "canceledSequences": "取消し・取出しで変化する" },
  "エラー": {
    "IllegalArgumentException": "直前に取り出した順序より前への登録、時刻が負など",
    "IllegalStateException": "同一時刻のイベント数が上限を超えた（ループの疑い）"
  },
  "補足": [
    "取消しは遅延削除。取り出し時に読み飛ばす",
    "取消し件数が生存件数を超え、かつ一定件数以上で再構築する（RK-02の対策）",
    "maxEventsPerInstantの既定値は仮置き。計測後に決める"
  ]
}
*/
final class EventQueue(
    private val maxEventsPerInstant: Int = DEFAULT_MAX_EVENTS_PER_INSTANT,
) {
    // 未取出しのイベントを順序どおりに取り出す優先度付きキュー（取消し済みを含む）
    private var heap = java.util.PriorityQueue<ScheduledEvent>()
    // 取消し済みだがヒープにまだ残っている安定順序番号。取出し時に読み飛ばす
    private val canceledSequences = HashSet<Long>()
    // 登録済みで、まだ取り出されず取消されてもいない安定順序番号
    private val pendingSequences = HashSet<Long>()
    // 次に採番する安定順序番号
    private var nextSequence = 0L
    // 直前に取り出したイベント。これより前の順序の登録は拒否する
    private var lastPopped: ScheduledEvent? = null
    // 直前に取り出した時刻に、既に取り出した件数
    private var eventsAtLastInstant = 0

    /*
    {
      "責務": { "schedule": "イベントを順序キーつきで登録し、取消し用の識別子を返す" },
      "処理": [
        "直前に取り出した順序より前でないか検査する",
        "次の安定順序番号を採番する",
        "イベントをキューへ入れる"
      ],
      "引数": {
        "scheduledAtMs": "処理する論理時刻（ミリ秒）",
        "microRound": "同一時刻内のラウンド",
        "phase": "処理する位相",
        "payload": "イベントの内容"
      },
      "戻り値": { "token": "後から取消すための識別子" },
      "副作用": { "heap": "イベントを追加する", "nextSequence": "採番で1増える" },
      "エラー": { "IllegalArgumentException": "直前に取り出した順序より前の登録" }
    }
    */
    fun schedule(scheduledAtMs: Long, microRound: Int, phase: EventPhase, payload: Any): EventToken {
        val sequence = nextSequence
        val event = ScheduledEvent(scheduledAtMs, microRound, phase, sequence, payload)
        // 取り出し済みの順序より前に入れると、確定済みの処理より前へ割り込むため拒否する
        lastPopped?.let { last ->
            require(event > last) {
                "直前に取り出した順序より前には登録できません: last=${last.scheduledAtMs}/${last.microRound}/${last.phase}"
            }
        }
        nextSequence++
        heap.add(event)
        pendingSequences.add(sequence)
        return EventToken(sequence)
    }

    /*
    {
      "責務": { "popNext": "取消し済みを除いた最早のイベントを取り出す" },
      "処理": [
        "取消し済みの先頭を読み飛ばす",
        "残った先頭を取り出して直前の順序として記録する",
        "同一時刻の取出し件数を数え、上限を超えたら失敗させる"
      ],
      "戻り値": { "event": "取り出したイベント。残っていなければnull" },
      "副作用": { "heap": "取り出したイベントを除く", "lastPopped": "取り出したイベントで更新する" },
      "エラー": { "IllegalStateException": "同一時刻の取出し件数が上限を超えた（ループの疑い）" }
    }
    */
    fun popNext(): ScheduledEvent? {
        val event = peekNext() ?: return null
        // 上限の検査は、取り出す前に行う（失敗しても予約は失われない）
        val previousInstant = lastPopped?.scheduledAtMs
        val count = if (previousInstant == event.scheduledAtMs) eventsAtLastInstant + 1 else 1
        check(count <= maxEventsPerInstant) {
            "同一時刻のイベントが上限 $maxEventsPerInstant を超えました（時刻=${event.scheduledAtMs}, ラウンド=${event.microRound}）。ループの疑い"
        }
        heap.poll()
        pendingSequences.remove(event.stableSequence)
        eventsAtLastInstant = count
        lastPopped = event
        return event
    }

    /*
    {
      "責務": { "peekNext": "取消し済みを除いた最早のイベントを、取り出さずに返す" },
      "処理": ["取消し済みの先頭を捨てる", "残った先頭を返す（取り出さない）"],
      "戻り値": { "event": "最早のイベント。残っていなければnull" },
      "副作用": { "heap": "取消し済みの先頭を取り除く" },
      "補足": ["予約の種類を見てから取り出すための口（共有キューで他の種類のイベントを失わないため）"]
    }
    */
    fun peekNext(): ScheduledEvent? {
        // 取消し済みは見ずに捨てる
        while (true) {
            val head = heap.peek() ?: return null
            if (!canceledSequences.remove(head.stableSequence)) return head
            heap.poll()
        }
    }

    /*
    {
      "責務": { "isPending": "イベントがまだ取り出されず、取り消されてもいないか返す" },
      "処理": ["保留中の番号の集合に含まれるか調べる"],
      "引数": { "token": "調べるイベントの識別子" },
      "戻り値": { "pending": "保留中ならtrue" }
    }
    */
    fun isPending(token: EventToken): Boolean = pendingSequences.contains(token.raw)

    /*
    {
      "責務": { "cancel": "保留中のイベントを取り消す" },
      "処理": ["保留中か調べ、保留から外す", "取消し集合に加える", "取消しが多ければ再構築する"],
      "引数": { "token": "取消すイベントの識別子" },
      "戻り値": { "canceled": "取り消せたらtrue。取り出し済み・取消し済みならfalse" },
      "副作用": { "pendingSequences": "取り除く", "canceledSequences": "加える", "heap": "再構築することがある" }
    }
    */
    fun cancel(token: EventToken): Boolean {
        // 未取出しで取消されていない番号だけ取消せる。それ以外（取出し済み・取消し済み）は何もしない
        if (!pendingSequences.remove(token.raw)) return false
        canceledSequences.add(token.raw)
        // 取消し済みが生存件数を超えたら、ヒープを作り直して失効の蓄積を防ぐ
        if (canceledSequences.size > COMPACTION_MIN && canceledSequences.size > liveCount()) {
            compact()
        }
        return true
    }

    /*
    {
      "責務": { "liveCount": "取消し済みを除いた未取出しのイベント数を返す" },
      "処理": ["取消しを除いて未取出しの件数として、登録済み・未取出し・未取消しの予約の数（pendingSequences の件数）を返す"],
      "戻り値": { "count": "有効な未取出しイベント数" }
    }
    */
    fun liveCount(): Int = pendingSequences.size

    /*
    {
      "責務": { "compact": "取消し済みのイベントを物理的に取り除く" },
      "処理": ["取消し済み以外を新しいヒープへ移す", "取消し集合を空にする"],
      "副作用": { "heap": "作り直す", "canceledSequences": "空にする" }
    }
    */
    private fun compact() {
        // 取消し済み以外だけを新しいヒープへ入れ直す
        val rebuilt = java.util.PriorityQueue<ScheduledEvent>()
        heap.filterTo(rebuilt) { !canceledSequences.contains(it.stableSequence) }
        heap = rebuilt
        canceledSequences.clear()
    }

    /*
    {
      "責務": { "storedCount": "ヒープに格納中の要素数（取消し済みを含む）を返す。失効の蓄積を計測するための診断値" },
      "処理": ["ヒープの件数を返す"],
      "戻り値": { "count": "格納中の要素数（有効件数 liveCount 以上）" },
      "補足": ["計測専用。制御の判断には使わない"]
    }
    */
    fun storedCount(): Int = heap.size

    /*
    {
      "責務": { "exportState": "境界（イベント取出し後）の未取出しイベントと採番状態を、保存用の値として返す" },
      "処理": [
        "取消し済みを除いた未取出しイベントを順序どおりに集める",
        "採番の次の値と直前に取り出した情報を添える"
      ],
      "戻り値": { "state": "復元に必要な全状態" },
      "補足": ["取消し済みのイベントは保存しない（復元後は存在しない扱い）"]
    }
    */
    fun exportState(): EventQueueState {
        // 取消し済み以外を順序どおりに並べる（ヒープの内部配列の順には依存しない）
        val live = heap.filter { pendingSequences.contains(it.stableSequence) }.sorted()
        return EventQueueState(live, nextSequence, lastPopped, eventsAtLastInstant)
    }

    companion object {
        /*
        {
          "責務": { "fromState": "保存された状態からイベントキューを復元する" },
          "処理": [
            "未取出しイベントの安定順序番号が重複しないか検査する",
            "採番の次の値より小さいか検査する",
            "直前に取り出した順序より後か検査する",
            "状態を設定したキューを作る"
          ],
          "引数": {
            "state": "保存されていた状態",
            "maxEventsPerInstant": "同一時刻に取り出せる上限"
          },
          "戻り値": { "queue": "復元されたキュー" },
          "エラー": { "IllegalArgumentException": "番号の重複・採番との不整合・直前の取出しと矛盾する予約" }
        }
        */
        fun fromState(
            state: EventQueueState,
            maxEventsPerInstant: Int = DEFAULT_MAX_EVENTS_PER_INSTANT,
        ): EventQueue {
            val queue = EventQueue(maxEventsPerInstant)
            // 安定順序番号の重複は、取出し順を決められなくなるため拒否する
            require(state.events.map { it.stableSequence }.toSet().size == state.events.size) {
                "安定順序番号が重複しています"
            }
            state.events.forEach { event ->
                require(event.stableSequence < state.nextSequence) { "採番の次の値と矛盾する番号です: ${event.stableSequence}" }
                state.lastPopped?.let { last ->
                    require(event > last) { "直前に取り出した順序より前の予約があります" }
                }
                queue.heap.add(event)
                queue.pendingSequences.add(event.stableSequence)
            }
            queue.nextSequence = state.nextSequence
            queue.lastPopped = state.lastPopped
            queue.eventsAtLastInstant = state.eventsAtLastInstant
            return queue
        }

        // 同一時刻に取り出せる既定の上限（仮置き。計測後に決める）
        const val DEFAULT_MAX_EVENTS_PER_INSTANT = 100_000
        // これ未満の取消し件数では再構築しない（小さな再構築の繰り返しを避ける）
        private const val COMPACTION_MIN = 64
    }
}
