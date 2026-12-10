package com.tomiya.citybuilder.process

/*
{
  "責務": { "SimulationSettings": "処理の細かさの設定（論理の一歩の長さ）と、自動の時刻の進みの有無を持つ" },
  "フィールド": {
    "stepMillis": "論理の一歩の長さ（ミリ秒）。小さいほど細かく進む",
    "realtime": "true の時、実行中の経過時間に合わせて自動で一歩ずつ進める（既定は true）"
  },
  "処理": ["設定の値を検証して作る", "設定のキーは simulation. で始まる"],
  "補足": ["既定値は 1000 ミリ秒で、自動の進みは有効。設定がない時はこの値を使う", "一歩の長さは処理の刻みにだけ使い、ルールの数値は変えない"]
}
*/
final data class SimulationSettings(
    val stepMillis: Long = DEFAULT_STEP_MILLIS,
    val realtime: Boolean = true,
) {
    init {
        require(stepMillis in MIN_STEP_MILLIS..MAX_STEP_MILLIS) {
            "simulation.step_ms は $MIN_STEP_MILLIS から $MAX_STEP_MILLIS の範囲にしてください: $stepMillis"
        }
    }

    companion object {
        // 設定のキーの接頭辞（この型が読むキーの範囲）
        const val PREFIX = "simulation."
        const val DEFAULT_STEP_MILLIS = 1000L
        const val MIN_STEP_MILLIS = 10L
        const val MAX_STEP_MILLIS = 60_000L
        // 一歩の長さのキーと、自動の時刻の進みのキー（既定は無効）
        const val STEP_KEY = "${PREFIX}step_ms"
        const val REALTIME_KEY = "${PREFIX}realtime"
        // 自動の時刻の進みの既定値（普通に遊ぶと時刻は自然に進む）
        const val DEFAULT_REALTIME = true

        /*
        {
          "責務": { "from": "キーと値のマップから処理の設定を作る（接頭辞の無いキーは無視する）" },
          "処理": ["simulation. のキーを集める", "未知のキーを拒否する", "値を数と真偽にして検証する"],
          "引数": { "pairs": "設定ファイルのキーと値" },
          "戻り値": "処理の設定。キーが無ければ既定値",
          "エラー": { "IllegalArgumentException": "未知のキー、数値でない、範囲外、true/false でない" }
        }
        */
        fun from(pairs: Map<String, String>): SimulationSettings {
            val own = pairs.filterKeys { it.startsWith(PREFIX) }
            val unknown = own.keys - setOf(STEP_KEY, REALTIME_KEY)
            require(unknown.isEmpty()) { "未知の処理の設定があります: ${unknown.sorted().joinToString(", ")}" }
            val step = own[STEP_KEY]?.let { parseStep(it) } ?: DEFAULT_STEP_MILLIS
            val realtime = own[REALTIME_KEY]?.let { parseFlag(it) } ?: DEFAULT_REALTIME
            return SimulationSettings(step, realtime)
        }
    }
}

/*
{
  "責務": { "parseStep": "一歩の長さの文字を数にし、範囲を検証する" },
  "引数": { "text": "設定の値" },
  "戻り値": "一歩の長さ（ミリ秒）",
  "エラー": { "IllegalArgumentException": "数値でない、または範囲外" }
}
*/
private fun parseStep(text: String): Long {
    val value = text.toLongOrNull()
        ?: throw IllegalArgumentException("数値ではありません: ${SimulationSettings.STEP_KEY}=$text")
    return SimulationSettings(value).stepMillis
}

/*
{
  "責務": { "parseFlag": "true か false の文字を真偽にする" },
  "引数": { "text": "設定の値" },
  "戻り値": "真偽",
  "エラー": { "IllegalArgumentException": "true でも false でもない" }
}
*/
private fun parseFlag(text: String): Boolean = when (text) {
    "true" -> true
    "false" -> false
    else -> throw IllegalArgumentException("true か false にしてください: ${SimulationSettings.REALTIME_KEY}=$text")
}
