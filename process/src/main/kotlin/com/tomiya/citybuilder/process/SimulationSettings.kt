package com.tomiya.citybuilder.process

/*
{
  "責務": { "SimulationSettings": "処理の細かさの設定（論理の一歩の長さ）を持つ" },
  "フィールド": { "stepMillis": "論理の一歩の長さ（ミリ秒）。小さいほど細かく進む" },
  "処理": ["設定の値を検証して作る", "設定のキーは simulation. で始まる"],
  "補足": ["既定値は 1000 ミリ秒。設定がない時はこの値を使う", "一歩の長さは処理の刻みにだけ使い、ルールの数値は変えない"]
}
*/
final data class SimulationSettings(val stepMillis: Long = DEFAULT_STEP_MILLIS) {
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

        /*
        {
          "責務": { "from": "キーと値のマップから処理の設定を作る（接頭辞の無いキーは無視する）" },
          "処理": ["simulation. のキーを集める", "未知のキーを拒否する", "値を数にして検証する"],
          "引数": { "pairs": "設定ファイルのキーと値" },
          "戻り値": "処理の設定。キーが無ければ既定値",
          "エラー": { "IllegalArgumentException": "未知のキー、数値でない、範囲外" }
        }
        */
        fun from(pairs: Map<String, String>): SimulationSettings {
            val own = pairs.filterKeys { it.startsWith(PREFIX) }
            val unknown = own.keys - setOf("${PREFIX}step_ms")
            require(unknown.isEmpty()) { "未知の処理の設定があります: ${unknown.sorted().joinToString(", ")}" }
            val text = own["${PREFIX}step_ms"] ?: return SimulationSettings()
            val value = text.toLongOrNull() ?: throw IllegalArgumentException("数値ではありません: ${PREFIX}step_ms=$text")
            return SimulationSettings(value)
        }
    }
}
