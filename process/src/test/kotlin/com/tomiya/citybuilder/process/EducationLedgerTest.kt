package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 学校の枠・在学・卒業・教育を受けた割合が、一貫して数えられることを確認する
final class EducationLedgerTest {

    // 枠が二つなら、三人目は在学できず、卒業すると枠が空くことを確認する
    @Test
    fun enrollmentIsLimitedBySeats() {
        val ledger = EducationLedger(schoolSeats = 2L)
        assertTrue(ledger.enroll(CitizenId(1L)))
        assertTrue(ledger.enroll(CitizenId(2L)))
        assertFalse(ledger.enroll(CitizenId(3L)))
        assertTrue(ledger.graduate(CitizenId(1L), higher = false))
        assertTrue(ledger.enroll(CitizenId(3L)))
        assertEquals(2, ledger.enrolledCount())
    }

    // 在学中・卒業済みの住民は二重に在学できず、在学していない住民は卒業できないことを確認する
    @Test
    fun enrolledOrGraduatedCitizenCannotEnrollAgain() {
        val ledger = EducationLedger(schoolSeats = 5L)
        ledger.enroll(CitizenId(1L))
        assertFalse(ledger.enroll(CitizenId(1L)))
        assertFalse(ledger.graduate(CitizenId(2L), higher = true))
        ledger.graduate(CitizenId(1L), higher = true)
        assertFalse(ledger.enroll(CitizenId(1L)))
        assertEquals(EducationLevel.HIGHER, ledger.levelOf(CitizenId(1L)))
        assertEquals(EducationLevel.NONE, ledger.levelOf(CitizenId(9L)))
    }

    // 教育を受けた割合は、BASIC 以上の人数の百分率で、総住民が 0 なら 0 になることを確認する
    @Test
    fun educatedPercentCountsBasicOrHigher() {
        val ledger = EducationLedger(schoolSeats = 10L)
        ledger.enroll(CitizenId(1L))
        ledger.enroll(CitizenId(2L))
        ledger.enroll(CitizenId(3L))
        ledger.graduate(CitizenId(1L), higher = false)
        ledger.graduate(CitizenId(2L), higher = true)
        assertEquals(50, ledger.educatedPercent(4L))
        assertEquals(0, ledger.educatedPercent(0L))
        assertThrows(IllegalArgumentException::class.java) { ledger.educatedPercent(-1L) }
        assertThrows(IllegalArgumentException::class.java) { EducationLedger(schoolSeats = -1L) }
    }
}
