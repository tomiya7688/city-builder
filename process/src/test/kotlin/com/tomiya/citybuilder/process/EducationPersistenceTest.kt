package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EducationRecord
import com.tomiya.citybuilder.shared.EnrolledRecord
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 教育の台帳が保存と復元で一致し、枠と重なりの検査が復元の時にも働くことを確認する
final class EducationPersistenceTest {

    // 在学二人と、卒業した二人（基礎と高等）を保存して戻すと、同じ状態になることを確認する
    @Test
    fun roundTripKeepsEnrollmentAndLevels() {
        val ledger = EducationLedger(schoolSeats = 3L)
        ledger.enroll(CitizenId(1L))
        ledger.enroll(CitizenId(2L))
        ledger.enroll(CitizenId(3L))
        ledger.graduate(CitizenId(3L), higher = true)
        ledger.enroll(CitizenId(4L))
        ledger.graduate(CitizenId(4L), higher = false)
        val parts = WorldParts.empty(SimulationClock(), GroupRegistry(), EventQueue(), TerrainGrid(20, 20, emptySet()))
        val snapshot = WorldSnapshotter().capture(parts, education = ledger)
        val restored = WorldSnapshotter().restoreEducation(snapshot, schoolSeats = 3L)
        assertEquals(ledger.exportState(), restored.exportState())
        assertEquals(2, restored.enrolledCount())
        assertEquals(EducationLevel.HIGHER, restored.levelOf(CitizenId(3L)))
        assertEquals(EducationLevel.BASIC, restored.levelOf(CitizenId(4L)))
    }

    // 枠を超える在学、在学と卒業の重なり、未就学の段階は、復元の時に拒否されることを確認する
    @Test
    fun restoreRejectsOverflowOverlapAndNoneLevel() {
        val parts = WorldParts.empty(SimulationClock(), GroupRegistry(), EventQueue(), TerrainGrid(20, 20, emptySet()))
        val over = EducationLedger(schoolSeats = 5L)
        over.enroll(CitizenId(1L))
        over.enroll(CitizenId(2L))
        val overSnapshot = WorldSnapshotter().capture(parts, education = over)
        assertThrows(IllegalArgumentException::class.java) { WorldSnapshotter().restoreEducation(overSnapshot, schoolSeats = 1L) }

        val overlap = EducationLedger(schoolSeats = 5L)
        overlap.enroll(CitizenId(7L))
        overlap.graduate(CitizenId(7L), higher = false)
        overlap.enroll(CitizenId(8L))
        val overlapSnapshot = WorldSnapshotter().capture(parts, education = overlap)
        val forged = overlapSnapshot.copy(enrolled = listOf(EnrolledRecord(7L)))
        assertThrows(IllegalArgumentException::class.java) { WorldSnapshotter().restoreEducation(forged, schoolSeats = 5L) }

        val noneLevel = overlapSnapshot.copy(enrolled = emptyList(), education = listOf(EducationRecord(9L, 0)))
        assertThrows(IllegalArgumentException::class.java) { WorldSnapshotter().restoreEducation(noneLevel, schoolSeats = 5L) }
    }
}
