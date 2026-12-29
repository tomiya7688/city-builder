package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

/*
{
  "責務": { "CityEnvironmentTest": "汚染の蓄積・減衰・満足度の重み計算・地価の算出と入力検証を確かめる" }
}
*/
final class CityEnvironmentTest {
    /*
    {
      "責務": { "accumulatesAndDecaysPollution": "汚染の加算・種別合算・自然減衰（下限0）を確かめる" }
    }
    */
    @Test
    fun accumulatesAndDecaysPollution() {
        val env = CityEnvironment()
        val factory = BuildingId(1L)
        env.addPollution(factory, PollutionKind.AIR, 10L)
        env.addPollution(factory, PollutionKind.NOISE, 4L)
        assertEquals(14L, env.totalPollution(factory))

        env.decayAll(6L)
        assertEquals(4L, env.pollutionOf(factory, PollutionKind.AIR))
        assertEquals(0L, env.pollutionOf(factory, PollutionKind.NOISE))

        env.decayAll(10L)
        assertEquals(0L, env.totalPollution(factory))
    }

    /*
    {
      "責務": { "computesWeightedHappinessAndClampedLandValue": "満足度と地価の計算式を確かめる" }
    }
    */
    @Test
    fun computesWeightedHappinessAndClampedLandValue() {
        val env = CityEnvironment()
        val breakdown = env.evaluateHappiness(
            housing = 80,
            jobs = 60,
            commute = 70,
            services = 100,
            environment = 40,
        )
        // (80*20 + 60*20 + 70*20 + 100*25 + 40*15) / 100 = 7300 / 100 = 73
        assertEquals(73, breakdown.total)

        assertEquals(85, env.evaluateLandValue(access = 80, services = 60, parkBonus = 20, pollutionPenalty = 5))
        assertEquals(0, env.evaluateLandValue(access = 10, services = 10, parkBonus = 0, pollutionPenalty = 50))
        assertEquals(100, env.evaluateLandValue(access = 90, services = 90, parkBonus = 30, pollutionPenalty = 0))
    }

    /*
    {
      "責務": { "rejectsOutOfRangeInputs": "範囲外のスコアや負値を拒否することを確かめる" }
    }
    */
    @Test
    fun rejectsOutOfRangeInputs() {
        val env = CityEnvironment()
        assertThrows(IllegalArgumentException::class.java) { env.addPollution(BuildingId(1L), PollutionKind.AIR, -1L) }
        assertThrows(IllegalArgumentException::class.java) { env.decayAll(-1L) }
        assertThrows(IllegalArgumentException::class.java) { env.evaluateHappiness(101, 50, 50, 50, 50) }
        assertThrows(IllegalArgumentException::class.java) { env.evaluateLandValue(-1, 50, 0, 0) }
    }
}
