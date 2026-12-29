package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/*
{
  "責務": { "CityDisastersTest": "災害の発生・影響建物集計・復旧・不正入力拒否を検証する" }
}
*/
final class CityDisastersTest {
    /*
    {
      "責務": { "tracksActiveIncidentsAndResolvesCleanly": "発生と解決で進行中災害・影響建物が正しく更新されることを確かめる" }
    }
    */
    @Test
    fun tracksActiveIncidentsAndResolvesCleanly() {
        val tracker = DisasterTracker()
        val id = DisasterId(1L)
        val b1 = BuildingId(10L)
        val b2 = BuildingId(11L)
        tracker.trigger(id, DisasterKind.FLOOD, 65, setOf(b1, b2))

        assertEquals(1, tracker.activeIncidents().size)
        assertEquals(setOf(b1, b2), tracker.activeAffectedBuildings())

        assertTrue(tracker.resolve(id))
        assertFalse(tracker.resolve(id))
        assertEquals(emptyList<DisasterIncident>(), tracker.activeIncidents())
        assertEquals(emptySet<BuildingId>(), tracker.activeAffectedBuildings())
    }

    /*
    {
      "責務": { "rejectsDuplicateIdAndInvalidSeverity": "重複 ID と範囲外の深刻度を拒否することを確かめる" }
    }
    */
    @Test
    fun rejectsDuplicateIdAndInvalidSeverity() {
        val tracker = DisasterTracker()
        val id = DisasterId(1L)
        tracker.trigger(id, DisasterKind.EARTHQUAKE, 80, emptySet())
        assertThrows(IllegalArgumentException::class.java) {
            tracker.trigger(id, DisasterKind.STORM, 20, emptySet())
        }
        assertThrows(IllegalArgumentException::class.java) {
            DisasterIncident(DisasterId(2L), DisasterKind.STORM, 0, emptySet(), true)
        }
    }
}
