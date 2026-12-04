package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 通知の記録（新しい順・上限で古いものを捨てる）を確認する
final class NotificationLogTest {

    // 新しい順に返し、上限を超えたら一番古いものが捨てられることを確認する
    @Test
    fun keepsNewestWithinCapacity() {
        val log = NotificationLog(2)
        log.record(1L, "一つ目")
        log.record(2L, "二つ目")
        log.record(3L, "三つ目")
        assertEquals(listOf("三つ目", "二つ目"), log.newest(10).map { it.message })
        assertEquals(listOf("三つ目"), log.newest(1).map { it.message })
    }

    // 上限が1未満の通知の記録は作れないことを確認する
    @Test
    fun rejectsNonPositiveCapacity() {
        assertThrows(IllegalArgumentException::class.java) { NotificationLog(0) }
    }

    // 負の件数の問い合わせは拒否されることを確認する
    @Test
    fun rejectsNegativeCount() {
        assertThrows(IllegalArgumentException::class.java) { NotificationLog(1).newest(-1) }
    }
}
