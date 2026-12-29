package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/*
{
  "責務": { "GameScenarioTest": "サンドボックス不終了・シナリオ達成・連続赤字失敗の判定を検証する" }
}
*/
final class GameScenarioTest {
    /*
    {
      "責務": { "evaluatesSandboxAchievementAndFailure": "各モードと条件での判定結果を確かめる" }
    }
    */
    @Test
    fun evaluatesSandboxAchievementAndFailure() {
        val goal = ScenarioGoal("starter", targetPopulation = 50, targetBalance = 1000L, targetHappiness = 70, maxConsecutiveDeficitPeriods = 3)

        assertEquals(ScenarioOutcome.IN_PROGRESS, ScenarioEvaluator.evaluate(GameMode.SANDBOX, goal, 0, 0L, 0, 10))
        assertEquals(ScenarioOutcome.IN_PROGRESS, ScenarioEvaluator.evaluate(GameMode.SCENARIO, goal, 40, 1200L, 80, 0))
        assertEquals(ScenarioOutcome.ACHIEVED, ScenarioEvaluator.evaluate(GameMode.SCENARIO, goal, 50, 1000L, 70, 0))
        assertEquals(ScenarioOutcome.FAILED, ScenarioEvaluator.evaluate(GameMode.SCENARIO, goal, 100, 2000L, 90, 3))
    }
}
