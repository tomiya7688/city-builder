package com.tomiya.citybuilder.process

/*
{
  "責務": { "ScheduledEvent": "予約されたイベントと、その安定順序キーを保持する" },
  "フィールド": {
    "scheduledAtMs": "処理する論理時刻（ミリ秒、0以上）",
    "microRound": "同一時刻内で位相を逆行させるための回数（0以上）",
    "phase": "同一時刻・同一ラウンド内の処理位相",
    "stableSequence": "キューが登録順に採番した決定的な番号",
    "token": "取消しに使う識別子（stableSequenceと同じ値）",
    "payload": "イベントの内容を表す不透明な値（キューは解釈しない）"
  },
  "処理": ["順序キーを比較可能な形で保持する"],
  "エラー": { "IllegalArgumentException": "時刻・microRoundが負の値" },
  "補足": ["順序は (scheduledAtMs, microRound, phase.order, stableSequence) の辞書式順", "payloadは順序に影響しない"]
}
*/
final class ScheduledEvent(
    val scheduledAtMs: Long,
    val microRound: Int,
    val phase: EventPhase,
    val stableSequence: Long,
    val payload: Any,
) : Comparable<ScheduledEvent> {

    init {
        // 論理時刻は負にならない前提で扱うため、生成時点で検査する
        require(scheduledAtMs >= 0) { "scheduledAtMs は 0 以上である必要があります: $scheduledAtMs" }
        require(microRound >= 0) { "microRound は 0 以上である必要があります: $microRound" }
    }

    /*
    {
      "責務": { "compareTo": "安定順序キーの辞書式順で比較する" },
      "処理": ["時刻を比較する", "microRoundを比較する", "phaseの順序値を比較する", "stableSequenceを比較する"],
      "引数": { "other": "比較対象のイベント" },
      "戻り値": { "result": "自分が先なら負、同順なら0、後なら正" }
    }
    */
    override fun compareTo(other: ScheduledEvent): Int {
        // 時刻が最も優先される
        if (scheduledAtMs != other.scheduledAtMs) return scheduledAtMs.compareTo(other.scheduledAtMs)
        // 同時刻なら同一時刻内のラウンドで比べる
        if (microRound != other.microRound) return microRound.compareTo(other.microRound)
        // 同ラウンドなら位相の順序で比べる
        if (phase != other.phase) return phase.order.compareTo(other.phase.order)
        // 最後は登録順で必ず決まる
        return stableSequence.compareTo(other.stableSequence)
    }
}
