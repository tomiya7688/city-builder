package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EducationRecord
import com.tomiya.citybuilder.shared.EnrolledRecord
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 教育の台帳が保存と復元で一致し、在学の時刻と目標、枠と重なりの検査が復元の時にも働くことを確認する
final class EducationPersistenceTest {

    /*
    {
      "責務": { "emptyParts": "空の都市の部品を作る（テストの準備）" },
      "戻り値": { "parts": "空の都市の部品" }
    }
    */
    private fun emptyParts(): WorldParts =
        WorldParts.empty(SimulationClock(), GroupRegistry(), EventQueue(), TerrainGrid(20, 20, emptySet()))

    // 在学（時刻と目標を含む）と、卒業した二人（基礎と高等）を保存して戻すと、同じ状態になることを確認する
    @Test
    fun roundTripKeepsEnrollmentTimeLevelsAndTarget() {
        val ledger = EducationLedger(schoolSeats = 3L)
        ledger.enroll(CitizenId(1L), atMs = 400L, higher = true)
        ledger.enroll(CitizenId(2L), atMs = 900L, higher = false)
        ledger.enroll(CitizenId(3L), atMs = 0L, higher = true)
        ledger.graduate(CitizenId(3L))
        ledger.enroll(CitizenId(4L), atMs = 0L, higher = false)
        ledger.graduate(CitizenId(4L))
        val snapshot = WorldSnapshotter().capture(emptyParts(), education = ledger)
        val restored = WorldSnapshotter().restoreEducation(snapshot, schoolSeats = 3L)
        assertEquals(ledger.exportState(), restored.exportState())
        assertEquals(2, restored.enrolledCount())
        assertEquals(EducationLevel.HIGHER, restored.levelOf(CitizenId(3L)))
        assertEquals(EducationLevel.BASIC, restored.levelOf(CitizenId(4L)))
        assertEquals(
            restored.graduateDue(nowMs = 2_000L, basicMs = 1_000L, higherMs = 2_000L),
            ledger.graduateDue(nowMs = 2_000L, basicMs = 1_000L, higherMs = 2_000L),
        )
    }

    // 枠を超える在学、在学と卒業の重なり、未就学の段階、真偽でない値は、復元の時に拒否されることを確認する
    @Test
    fun restoreRejectsOverflowOverlapNoneLevelAndBadFlag() {
        val over = EducationLedger(schoolSeats = 5L)
        over.enroll(CitizenId(1L), atMs = 0L, higher = false)
        over.enroll(CitizenId(2L), atMs = 0L, higher = false)
        val overSnapshot = WorldSnapshotter().capture(emptyParts(), education = over)
        assertThrows(IllegalArgumentException::class.java) { WorldSnapshotter().restoreEducation(overSnapshot, schoolSeats = 1L) }

        val base = WorldSnapshotter().capture(emptyParts(), education = EducationLedger(schoolSeats = 5L))
        val overlap = base.copy(enrolled = listOf(EnrolledRecord(7L, 0L, 0)), education = listOf(EducationRecord(7L, 1)))
        assertThrows(IllegalArgumentException::class.java) { WorldSnapshotter().restoreEducation(overlap, schoolSeats = 5L) }

        val noneLevel = base.copy(education = listOf(EducationRecord(9L, 0)))
        assertThrows(IllegalArgumentException::class.java) { WorldSnapshotter().restoreEducation(noneLevel, schoolSeats = 5L) }

        val badFlag = base.copy(enrolled = listOf(EnrolledRecord(5L, 0L, 2)))
        assertThrows(IllegalArgumentException::class.java) { WorldSnapshotter().restoreEducation(badFlag, schoolSeats = 5L) }
    }
}
