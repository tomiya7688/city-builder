package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 通勤時間の切り上げ・上限と、施設の閉鎖の不変性を確認する
final class CommuteAndClosureTest {

    // 距離を移動速度で割り、端数を切り上げることを確認する
    @Test
    fun commuteRoundsUpAndRejectsBadInput() {
        val commute = CommuteTime(unitsPerHour = 4)
        assertEquals(0, commute.hoursFor(0))
        assertEquals(1, commute.hoursFor(1))
        assertEquals(1, commute.hoursFor(4))
        assertEquals(2, commute.hoursFor(5))
        assertThrows(IllegalArgumentException::class.java) { commute.hoursFor(-1) }
        assertThrows(IllegalArgumentException::class.java) { commute.hoursFor(4 * 24) }
        assertThrows(IllegalArgumentException::class.java) { CommuteTime(0) }
    }

    // 閉鎖と再開は元の値を変えず、家は閉鎖できないことを確認する
    @Test
    fun closuresAreImmutableAndHomeCannotClose() {
        val none = FacilityClosures.none()
        val closedShop = none.close(ActivityKind.SHOP)
        assertTrue(none.isOpen(ActivityKind.SHOP))
        assertFalse(closedShop.isOpen(ActivityKind.SHOP))
        assertTrue(closedShop.reopen(ActivityKind.SHOP).isOpen(ActivityKind.SHOP))
        assertTrue(closedShop.isOpen(ActivityKind.HOME))
        assertThrows(IllegalArgumentException::class.java) { none.close(ActivityKind.HOME) }
        assertThrows(IllegalArgumentException::class.java) { FacilityClosures.of(setOf(ActivityKind.HOME)) }
    }
}
