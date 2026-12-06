package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 一日の時間帯・在学と勤務の状態・通勤時間・閉鎖から、活動の種類と人数が決まることを確認する
final class ActivityCensusTest {

    private val census = ActivityCensus(DailySchedule.defaultSchedule())
    private val open = FacilityClosures.none()

    // 学校の時間帯に在学中の住民は学校、勤務の時間帯に勤務中の住民は勤務、どちらでもない時間は家になることを確認する
    @Test
    fun activityFollowsEnrollmentEmploymentAndHour() {
        assertEquals(ActivityKind.SCHOOL, census.activityOf(9, enrolled = true, employed = false, commuteHours = 0, closures = open))
        assertEquals(ActivityKind.WORK, census.activityOf(10, enrolled = false, employed = true, commuteHours = 0, closures = open))
        assertEquals(ActivityKind.HOME, census.activityOf(3, enrolled = true, employed = true, commuteHours = 0, closures = open))
        assertEquals(ActivityKind.SHOP, census.activityOf(18, enrolled = false, employed = false, commuteHours = 0, closures = open))
        assertEquals(ActivityKind.HOME, census.activityOf(12, enrolled = false, employed = false, commuteHours = 0, closures = open))
    }

    // 在学と勤務が同じ時間に重なったら学校が優先されることを確認する
    @Test
    fun schoolTakesPriorityOverWork() {
        val overlapping = DailySchedule(schoolStartHour = 9, schoolEndHour = 12, workStartHour = 9, workEndHour = 17, shopStartHour = 18, shopEndHour = 20)
        val both = ActivityCensus(overlapping)
        assertEquals(ActivityKind.SCHOOL, both.activityOf(10, enrolled = true, employed = true, commuteHours = 0, closures = open))
        assertEquals(ActivityKind.WORK, both.activityOf(13, enrolled = true, employed = true, commuteHours = 0, closures = open))
    }

    // 通勤時間の分だけ勤務が後ろにずれ、通勤の途中の時間は家として数えられることを確認する
    @Test
    fun commuteShiftsWorkLater() {
        // 勤務 9〜17 時、通勤 2 時間なら、11〜18 時に勤務中
        assertEquals(ActivityKind.HOME, census.activityOf(9, enrolled = false, employed = true, commuteHours = 2, closures = open))
        assertEquals(ActivityKind.HOME, census.activityOf(10, enrolled = false, employed = true, commuteHours = 2, closures = open))
        assertEquals(ActivityKind.WORK, census.activityOf(11, enrolled = false, employed = true, commuteHours = 2, closures = open))
        assertEquals(ActivityKind.WORK, census.activityOf(16, enrolled = false, employed = true, commuteHours = 2, closures = open))
        assertEquals(ActivityKind.HOME, census.activityOf(20, enrolled = false, employed = true, commuteHours = 2, closures = open))
    }

    // 閉鎖中の職場・学校・店舗に向かう住民は、家に戻して数えられることを確認する（再計画）
    @Test
    fun closedFacilitiesReplanToHome() {
        val closed = FacilityClosures.of(setOf(ActivityKind.WORK, ActivityKind.SHOP))
        assertEquals(ActivityKind.HOME, census.activityOf(10, enrolled = false, employed = true, commuteHours = 0, closures = closed))
        assertEquals(ActivityKind.HOME, census.activityOf(18, enrolled = false, employed = false, commuteHours = 0, closures = closed))
        assertEquals(ActivityKind.SCHOOL, census.activityOf(10, enrolled = true, employed = false, commuteHours = 0, closures = closed))
    }

    // 人数は種類ごとに数えられ、住民がいない種類も 0 で含まれ、閉鎖の再計画が人数に反映されることを確認する
    @Test
    fun countsEveryKindIncludingZero() {
        val people = mapOf(
            EntityId(1L) to Pair(true, false),
            EntityId(2L) to Pair(false, true),
            EntityId(3L) to Pair(false, true),
        )
        val counts = census.count(10, people, commuteHours = 0, closures = open)
        assertEquals(1, counts[ActivityKind.SCHOOL])
        assertEquals(2, counts[ActivityKind.WORK])
        assertEquals(0, counts[ActivityKind.SHOP])
        assertEquals(0, counts[ActivityKind.HOME])
        val closedCounts = census.count(10, people, commuteHours = 0, closures = FacilityClosures.of(setOf(ActivityKind.WORK)))
        assertEquals(2, closedCounts[ActivityKind.HOME])
        assertThrows(IllegalArgumentException::class.java) { census.count(24, people, commuteHours = 0, closures = open) }
    }

    // 時間帯の不正（範囲外・開始が終了以上）と、一時間の長さが 1 未満の時は拒否されることを確認する
    @Test
    fun invalidScheduleAndClockAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            DailySchedule(schoolStartHour = 14, schoolEndHour = 8, workStartHour = 9, workEndHour = 17, shopStartHour = 18, shopEndHour = 20)
        }
        assertThrows(IllegalArgumentException::class.java) {
            DailySchedule(schoolStartHour = 8, schoolEndHour = 25, workStartHour = 9, workEndHour = 17, shopStartHour = 18, shopEndHour = 20)
        }
        assertThrows(IllegalArgumentException::class.java) { ClockHours(0L) }
    }

    // 論理時刻から時を求め、一日（24 時間）で一周することを確認する
    @Test
    fun hourWrapsEveryDay() {
        val clock = ClockHours(msPerHour = 1_000L)
        assertEquals(0, clock.hourOf(0L))
        assertEquals(9, clock.hourOf(9_500L))
        assertEquals(9, clock.hourOf(24L * 1_000L + 9_000L))
        assertThrows(IllegalArgumentException::class.java) { clock.hourOf(-1L) }
    }
}
