package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 学校の枠・在学・卒業・期間の判定・教育を受けた割合が、一貫して数えられることを確認する
final class EducationLedgerTest {

    // 枠が二つなら三人目は在学できず、卒業すると枠が空くことを確認する
    @Test
    fun enrollmentIsLimitedBySeats() {
        val ledger = EducationLedger(schoolSeats = 2L)
        assertTrue(ledger.enroll(CitizenId(1L), atMs = 0L, higher = false))
        assertTrue(ledger.enroll(CitizenId(2L), atMs = 0L, higher = false))
        assertFalse(ledger.enroll(CitizenId(3L), atMs = 0L, higher = false))
        assertTrue(ledger.graduate(CitizenId(1L)))
        assertTrue(ledger.enroll(CitizenId(3L), atMs = 0L, higher = true))
        assertEquals(2, ledger.enrolledCount())
    }

    // 在学中・卒業済みの住民は二重に在学できず、在学していない住民は卒業できないことを確認する
    @Test
    fun enrolledOrGraduatedCitizenCannotEnrollAgain() {
        val ledger = EducationLedger(schoolSeats = 5L)
        ledger.enroll(CitizenId(1L), atMs = 0L, higher = true)
        assertFalse(ledger.enroll(CitizenId(1L), atMs = 0L, higher = false))
        assertFalse(ledger.graduate(CitizenId(2L)))
        ledger.graduate(CitizenId(1L))
        assertFalse(ledger.enroll(CitizenId(1L), atMs = 0L, higher = false))
        assertEquals(EducationLevel.HIGHER, ledger.levelOf(CitizenId(1L)))
        assertEquals(EducationLevel.NONE, ledger.levelOf(CitizenId(9L)))
    }

    // 期間が過ぎた在学だけ、住民IDの昇順に卒業し、期間の前の在学は残ることを確認する（入った時刻が遅い在学は後で卒業する）
    @Test
    fun graduateDueUsesEnrollmentTimeAndLevelDuration() {
        val ledger = EducationLedger(schoolSeats = 10L)
        ledger.enroll(CitizenId(2L), atMs = 0L, higher = false)
        ledger.enroll(CitizenId(1L), atMs = 0L, higher = true)
        ledger.enroll(CitizenId(3L), atMs = 500L, higher = false)
        val early = ledger.graduateDue(nowMs = 1_000L, basicMs = 1_000L, higherMs = 3_000L)
        assertEquals(listOf(CitizenId(2L)), early)
        assertEquals(EducationLevel.BASIC, ledger.levelOf(CitizenId(2L)))
        assertEquals(EducationLevel.NONE, ledger.levelOf(CitizenId(1L)))
        val later = ledger.graduateDue(nowMs = 3_000L, basicMs = 1_000L, higherMs = 3_000L)
        assertEquals(listOf(CitizenId(1L), CitizenId(3L)), later)
        assertEquals(EducationLevel.HIGHER, ledger.levelOf(CitizenId(1L)))
        assertEquals(EducationLevel.BASIC, ledger.levelOf(CitizenId(3L)))
        assertEquals(0, ledger.enrolledCount())
    }

    // 教育を受けた割合は BASIC 以上の人数の百分率で、総住民が 0 なら 0 になることを確認する
    @Test
    fun educatedPercentCountsBasicOrHigher() {
        val ledger = EducationLedger(schoolSeats = 10L)
        ledger.enroll(CitizenId(1L), atMs = 0L, higher = false)
        ledger.enroll(CitizenId(2L), atMs = 0L, higher = true)
        ledger.enroll(CitizenId(3L), atMs = 0L, higher = false)
        ledger.graduate(CitizenId(1L))
        ledger.graduate(CitizenId(2L))
        assertEquals(50, ledger.educatedPercent(4L))
        assertEquals(0, ledger.educatedPercent(0L))
        assertThrows(IllegalArgumentException::class.java) { ledger.educatedPercent(-1L) }
        assertThrows(IllegalArgumentException::class.java) { EducationLedger(schoolSeats = -1L) }
    }

    // 期間や時刻が不正なら拒否されることを確認する
    @Test
    fun invalidDurationOrTimeIsRejected() {
        val ledger = EducationLedger(schoolSeats = 1L)
        assertThrows(IllegalArgumentException::class.java) { ledger.enroll(CitizenId(1L), atMs = -1L, higher = false) }
        assertThrows(IllegalArgumentException::class.java) { ledger.graduateDue(nowMs = 0L, basicMs = 0L, higherMs = 1L) }
        assertThrows(IllegalArgumentException::class.java) { ledger.graduateDue(nowMs = 0L, basicMs = 1L, higherMs = 0L) }
    }
}
