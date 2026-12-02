package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// EntityStateStore の登録・削除・差し替えの不変条件を確認する
final class EntityStateStoreTest {

    private val keyA = GroupKey(1L, 10L, 1L)
    private val keyB = GroupKey(2L, 10L, 1L)

    // 登録と差し替えで移動条件が正しく更新され、差し替え前の値が返ることを確認する
    @Test
    fun replaceReturnsPreviousKey() {
        val store = EntityStateStore()
        store.add(EntityId(1L), keyA)
        assertEquals(keyA, store.replace(EntityId(1L), keyB))
        assertEquals(keyB, store.keyOf(EntityId(1L)))
    }

    // 未登録IDの削除・差し替えを拒否することを確認する
    @Test
    fun rejectsOperationsOnUnknownId() {
        val store = EntityStateStore()
        assertThrows(IllegalArgumentException::class.java) { store.remove(EntityId(7L)) }
        assertThrows(IllegalArgumentException::class.java) { store.replace(EntityId(7L), keyA) }
        assertNull(store.keyOf(EntityId(7L)))
    }

    // 削除で直前の移動条件が返り、件数が減ることを確認する
    @Test
    fun removeReturnsKeyAndShrinks() {
        val store = EntityStateStore()
        store.add(EntityId(4L), keyA)
        assertEquals(keyA, store.remove(EntityId(4L)))
        assertEquals(0, store.size())
    }

    // allIds で得た写しは、その後の登録変更の影響を受けないことを確認する
    @Test
    fun allIdsReturnsSnapshot() {
        val store = EntityStateStore()
        store.add(EntityId(1L), keyA)
        val snapshot = store.allIds()
        store.add(EntityId(2L), keyB)
        assertEquals(1, snapshot.size)
        assertEquals(2, store.size())
    }
}
