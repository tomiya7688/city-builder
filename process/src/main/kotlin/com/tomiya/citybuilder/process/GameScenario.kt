package com.tomiya.citybuilder.process

/*
{
  "責務": { "GameMode": "ゲームモード（サンドボックス / シナリオ）を区別する（#69）" }
}
*/
enum class GameMode {
    SANDBOX,
    SCENARIO,
}

/*
{
  "責務": { "ScenarioOutcome": "シナリオの進行・達成・失敗の判定結果を表す" }
}
*/
enum class ScenarioOutcome {
    IN_PROGRESS,
    ACHIEVED,
    FAILED,
}

/*
{
  "責務": { "ScenarioGoal": "シナリオの達成条件と失敗条件を保持する（#69 基盤）" },
  "フィールド": {
    "id": "シナリオ識別子",
    "targetPopulation": "目標人口（0以上）",
    "targetBalance": "目標資金（0以上）",
    "targetHappiness": "目標満足度（0〜100）",
    "maxConsecutiveDeficitPeriods": "許容する連続赤字期間数（1以上）"
  }
}
*/
final data class ScenarioGoal(
    val id: String,
    val targetPopulation: Int,
    val targetBalance: Long,
    val targetHappiness: Int,
    val maxConsecutiveDeficitPeriods: Int,
) {
    init {
        require(id.isNotBlank()) { "シナリオIDは空にできません" }
        require(targetPopulation >= 0) { "目標人口は 0 以上である必要があります: $targetPopulation" }
        require(targetBalance >= 0L) { "目標資金は 0 以上である必要があります: $targetBalance" }
        require(targetHappiness in 0..100) { "目標満足度は 0〜100 である必要があります: $targetHappiness" }
        require(maxConsecutiveDeficitPeriods >= 1) { "許容赤字期間数は 1 以上である必要があります: $maxConsecutiveDeficitPeriods" }
    }
}

/*
{
  "責務": { "ScenarioEvaluator": "現在の都市指標からシナリオ達成・失敗を判定する（サンドボックスは終了しない）" }
}
*/
object ScenarioEvaluator {
    /*
    {
      "責務": { "evaluate": "モードと都市指標から現在の判定結果を返す" }
    }
    */
    fun evaluate(
        mode: GameMode,
        goal: ScenarioGoal,
        population: Int,
        balance: Long,
        happiness: Int,
        consecutiveDeficitPeriods: Int,
    ): ScenarioOutcome {
        if (mode == GameMode.SANDBOX) return ScenarioOutcome.IN_PROGRESS
        if (consecutiveDeficitPeriods >= goal.maxConsecutiveDeficitPeriods) return ScenarioOutcome.FAILED
        val reached = population >= goal.targetPopulation && balance >= goal.targetBalance && happiness >= goal.targetHappiness
        return if (reached) ScenarioOutcome.ACHIEVED else ScenarioOutcome.IN_PROGRESS
    }
}
