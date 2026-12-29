package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/*
{
  "責務": { "CityMilestonesTest": "成長段階の解放と重複解放防止を検証する" }
}
*/
final class CityMilestonesTest {
    /*
    {
      "責務": { "unlocksMilestonesOnceWhenThresholdsMet": "人口と資金の条件を満たした段階だけが一度ずつ解放されることを確かめる" }
    }
    */
    @Test
    fun unlocksMilestonesOnceWhenThresholdsMet() {
        val tracker = MilestoneTracker(
            listOf(
                CityMilestone("hamlet", 10, 100L),
                CityMilestone("town", 100, 1000L),
            ),
        )
        assertEquals(emptyList<String>(), tracker.evaluate(5, 500L))
        assertEquals(listOf("hamlet"), tracker.evaluate(10, 500L))
        assertEquals(emptyList<String>(), tracker.evaluate(15, 500L))
        assertEquals(listOf("town"), tracker.evaluate(120, 1200L))
        assertEquals(setOf("hamlet", "town"), tracker.unlockedIds())
    }
}
