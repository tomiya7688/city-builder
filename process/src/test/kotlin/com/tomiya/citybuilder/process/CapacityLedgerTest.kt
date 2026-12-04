package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 容量台帳の解放の規則（進入と同じ区間・競合領域の組でなければ解放できない）を確認する
final class CapacityLedgerTest {

    private val sidewalk = Segment(SegmentId(1L), 10_000L, capacity = 50)
    private val crosswalk = Segment(SegmentId(2L), 12_000L, capacity = 20)
    private val zone = ConflictZoneId(1L)
    private val entry = Boundary(BoundaryId(10L), sidewalk.id, crosswalk.id, zone)
    private val ledger = CapacityLedger(TrafficGraph.create(listOf(sidewalk, crosswalk), listOf(entry), setOf(zone)))

    // 進入と同じ競合領域で退出すると、空きと競合領域の占有が戻ることを確認する
    @Test
    fun leaveWithSameZoneReleasesEverything() {
        ledger.admit(entry, 3)
        ledger.leave(crosswalk.id, zone, 3)
        assertEquals(20, ledger.freeSlots(crosswalk.id))
        assertTrue(ledger.isZoneFree(zone))
    }

    // 進入と違う競合領域で退出すると拒否され、占有は変わらないことを確認する
    @Test
    fun leaveWithDifferentZoneIsRejectedWithoutChange() {
        ledger.admit(entry, 3)
        assertThrows(IllegalArgumentException::class.java) { ledger.leave(crosswalk.id, null, 3) }
        assertEquals(17, ledger.freeSlots(crosswalk.id))
        assertEquals(false, ledger.isZoneFree(zone))
    }

    // 占有数を超える退出を拒否することを確認する
    @Test
    fun leaveMoreThanAdmittedIsRejected() {
        ledger.admit(entry, 2)
        assertThrows(IllegalArgumentException::class.java) { ledger.leave(crosswalk.id, zone, 3) }
        assertEquals(18, ledger.freeSlots(crosswalk.id))
    }
}
