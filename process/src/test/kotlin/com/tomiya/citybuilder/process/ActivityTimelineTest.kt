package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 論理時刻に合わせた一日の推移・時刻の間の移動・ピーク時刻が正しいことを確認する
final class ActivityTimelineTest {

    private val timeline = ActivityTimeline(
        ActivityCensus(DailySchedule.defaultSchedule()),
        ClockHours(msPerHour = 1_000L),
    )
    private val open = FacilityClosures.none()
    private val people = mapOf(
        EntityId(1L) to Pair(true, false),
        EntityId(2L) to Pair(false, true),
        EntityId(3L) to Pair(false, true),
    )

    // 論理時刻から時を求め、その時刻の人数を返すことを確認する
    @Test
    fun censusFollowsLogicalTime() {
        val at10 = timeline.censusAt(10_500L, people, commuteHours = 0, closures = open)
        assertEquals(1, at10[ActivityKind.SCHOOL])
        assertEquals(2, at10[ActivityKind.WORK])
        val at3 = timeline.censusAt(3_000L, people, commuteHours = 0, closures = open)
        assertEquals(3, at3[ActivityKind.HOME])
    }

    // 一日の推移は 24 個あり、学校と勤務のピークが時間帯の範囲に入ることを確認する
    @Test
    fun dayProfileHasTwentyFourHoursAndPeaks() {
        val profile = timeline.profileOfDay(people, commuteHours = 0, closures = open)
        assertEquals(24, profile.size)
        assertEquals(8, ActivityTimeline.peakHour(profile, ActivityKind.SCHOOL))
        assertEquals(9, ActivityTimeline.peakHour(profile, ActivityKind.WORK))
        assertEquals(0, ActivityTimeline.peakHour(profile, ActivityKind.HOME))
    }

    // 時刻の間に活動が変わった住民だけを数えることを確認する
    @Test
    fun movedCountsOnlyChangedPeople() {
        // 3 時は全員家、10 時は学校 1 人と勤務 2 人
        assertEquals(3, timeline.movedBetween(3, 10, people, commuteHours = 0, closures = open))
        assertEquals(0, timeline.movedBetween(3, 4, people, commuteHours = 0, closures = open))
    }

    // 不正な入力（推移の長さ・時刻・負の論理時刻）は拒否されることを確認する
    @Test
    fun invalidInputsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            ActivityTimeline.peakHour(listOf(mapOf(ActivityKind.HOME to 0)), ActivityKind.HOME)
        }
        assertThrows(IllegalArgumentException::class.java) {
            timeline.movedBetween(24, 3, people, commuteHours = 0, closures = open)
        }
        assertThrows(IllegalArgumentException::class.java) {
            timeline.censusAt(-1L, people, commuteHours = 0, closures = open)
        }
    }
}
