package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// GroupRegistry の不変条件（ID集合の保存、重複なし、失敗時の無変更）を確認する（検証計画 C01）
final class GroupRegistryTest {

    private val keyA = GroupKey(segmentId = 1L, nextBoundaryId = 10L, travelModelRevision = 1L)
    private val keyB = GroupKey(segmentId = 2L, nextBoundaryId = 10L, travelModelRevision = 1L)
    private val keyC = GroupKey(segmentId = 3L, nextBoundaryId = 11L, travelModelRevision = 1L)

    // 1000IDを10集団へ分類し、分割・統合してもID集合と索引の一致が保たれることを確認する（C01）
    @Test
    fun keepsIdSetAcrossSplitAndMerge() {
        val registry = GroupRegistry()
        val all = (1L..1000L).map { EntityId(it) }
        // 10集団へ分類する（IDの剰余で割り当て、移動条件は10種類）
        all.forEach { id ->
            registry.register(id, GroupKey(segmentId = id.raw % 10, nextBoundaryId = 0L, travelModelRevision = 1L))
        }
        assertEquals(1000, registry.allIds().size)
        assertTrue(registry.isConsistent())

        // 一つの集団を半分の条件へ分割する
        val firstGroup = registry.membersOf(GroupKey(0L, 0L, 1L))
        val half = firstGroup.take(firstGroup.size / 2)
        registry.transfer(half, keyA)
        assertTrue(registry.isConsistent())
        assertEquals(half.size, registry.membersOf(keyA).size)

        // 全員を一つの条件へ統合する
        val everyone = registry.allIds()
        registry.transfer(everyone, keyB)
        assertEquals(everyone, registry.allIds())
        assertEquals(1000, registry.membersOf(keyB).size)
        assertTrue(registry.isConsistent())
    }

    // 未登録IDを含む移管は拒否され、どのIDの移動条件も変わらないことを確認する
    @Test
    fun rejectsTransferWithUnknownIdWithoutChangingAnything() {
        val registry = GroupRegistry()
        registry.register(EntityId(1L), keyA)
        registry.register(EntityId(2L), keyA)
        assertThrows(IllegalArgumentException::class.java) {
            registry.transfer(listOf(EntityId(1L), EntityId(99L)), keyB)
        }
        // 失敗しても既存IDは元の条件のままである
        assertEquals(keyA, registry.keyOf(EntityId(1L)))
        assertEquals(keyA, registry.keyOf(EntityId(2L)))
        assertTrue(registry.isConsistent())
    }

    // 同じIDを重複して指定した移管を拒否することを確認する
    @Test
    fun rejectsDuplicateIdsInTransfer() {
        val registry = GroupRegistry()
        registry.register(EntityId(1L), keyA)
        assertThrows(IllegalArgumentException::class.java) {
            registry.transfer(listOf(EntityId(1L), EntityId(1L)), keyB)
        }
        assertEquals(keyA, registry.keyOf(EntityId(1L)))
    }

    // 同じ条件への移管は移動数0で、状態が変わらないことを確認する
    @Test
    fun transferToSameKeyMovesNothing() {
        val registry = GroupRegistry()
        registry.register(EntityId(5L), keyC)
        assertEquals(0, registry.transfer(listOf(EntityId(5L)), keyC))
        assertTrue(registry.isConsistent())
    }

    // 登録済みIDの再登録を拒否し、既存の所属を壊さないことを確認する
    @Test
    fun rejectsDoubleRegistration() {
        val registry = GroupRegistry()
        registry.register(EntityId(3L), keyA)
        assertThrows(IllegalArgumentException::class.java) { registry.register(EntityId(3L), keyB) }
        assertEquals(keyA, registry.keyOf(EntityId(3L)))
        assertTrue(registry.isConsistent())
        assertFalse(registry.membersOf(keyB).contains(EntityId(3L)))
    }
}
