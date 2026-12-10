package com.tomiya.citybuilder.ui

/*
{
  "責務": { "RealtimeStepper": "フレームごとの経過時間を、一歩の長さの整数倍の歩数に変える" },
  "フィールド": {
    "stepMillis": "一歩の長さ（ミリ秒）",
    "maxStepsPerFrame": "一フレームで進める歩数の上限（止まった後の一気の進みを防ぐ）",
    "remainderMillis": "まだ一歩に届いていない端数（ミリ秒）"
  },
  "処理": ["経過時間を端数に足す", "一歩の整数倍を歩数にする", "上限を超えた分は捨てる"],
  "補足": ["上限を超えた分を捨てるのは、固まった後に大量の歩数を一度に進めないため", "端数は次のフレームへ持ち越す"]
}
*/
final class RealtimeStepper(
    private val stepMillis: Long,
    private val maxStepsPerFrame: Long = DEFAULT_MAX_STEPS_PER_FRAME,
) {
    private var remainderMillis = 0L

    init {
        require(stepMillis > 0) { "一歩の長さは正の数にしてください: $stepMillis" }
        require(maxStepsPerFrame > 0) { "一フレームの上限は正の数にしてください: $maxStepsPerFrame" }
    }

    /*
    {
      "責務": { "add": "経過時間を足し、進める歩数を返す" },
      "処理": ["端数に経過時間を足す", "一歩の整数倍を数える", "上限で切り、端数を一歩未満に保つ"],
      "引数": { "deltaMillis": "前のフレームからの経過時間（ミリ秒、0 以上）" },
      "戻り値": "このフレームで進める歩数（0 以上、上限以下）",
      "エラー": { "IllegalArgumentException": "経過時間が負の数" },
      "副作用": "端数を更新する"
    }
    */
    fun add(deltaMillis: Long): Long {
        require(deltaMillis >= 0) { "経過時間は 0 以上にしてください: $deltaMillis" }
        val total = remainderMillis + deltaMillis
        val steps = total / stepMillis
        // 上限を超えた分は捨て、端数だけを次へ持ち越す
        remainderMillis = total % stepMillis
        return minOf(steps, maxStepsPerFrame)
    }

    companion object {
        // 一フレームで進める歩数の既定の上限
        const val DEFAULT_MAX_STEPS_PER_FRAME = 100L
    }
}
