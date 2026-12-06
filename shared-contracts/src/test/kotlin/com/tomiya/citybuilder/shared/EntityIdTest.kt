package com.tomiya.citybuilder.shared

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// EntityId の不変条件（0以上のみ許可、値の保持）を確認する
final class EntityIdTest {

    // 0 を含む非負の値をそのまま保持できることを確認する
    @Test
    fun keepsNonNegativeRaw() {
        assertEquals(0L, EntityId(0L).raw)
        assertEquals(42L, EntityId(42L).raw)
    }

    // 負のIDが生成時に拒否されることを確認する
    @Test
    fun rejectsNegativeRaw() {
        assertThrows(IllegalArgumentException::class.java) { EntityId(-1L) }
    }
}
