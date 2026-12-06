package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 世帯と住民の所属（一人は一つの世帯に属する）を確認する（WORLD_CONSTRUCTION・POPULATION_ECONOMY の世帯）
final class HouseholdRegistryTest {

    // 住民を世帯に加えると所属が引け、外すと所属が消えることを確認する
    @Test
    fun membersJoinAndLeave() {
        val registry = HouseholdRegistry()
        registry.create(HouseholdId(1L))
        registry.addMember(HouseholdId(1L), CitizenId(7L))
        registry.addMember(HouseholdId(1L), CitizenId(8L))
        assertEquals(setOf(CitizenId(7L), CitizenId(8L)), registry.membersOf(HouseholdId(1L)))
        assertEquals(HouseholdId(1L), registry.householdOf(CitizenId(7L)))
        registry.removeMember(HouseholdId(1L), CitizenId(7L))
        assertNull(registry.householdOf(CitizenId(7L)))
    }

    // 住民が二つの世帯に属することと、世帯の二重作成や所属しない住民の退出を拒否することを確認する
    @Test
    fun rejectsDoubleMembershipAndBadOperations() {
        val registry = HouseholdRegistry()
        registry.create(HouseholdId(1L))
        registry.create(HouseholdId(2L))
        registry.addMember(HouseholdId(1L), CitizenId(7L))
        assertThrows(IllegalArgumentException::class.java) { registry.addMember(HouseholdId(2L), CitizenId(7L)) }
        assertThrows(IllegalArgumentException::class.java) { registry.create(HouseholdId(1L)) }
        assertThrows(IllegalArgumentException::class.java) { registry.removeMember(HouseholdId(2L), CitizenId(7L)) }
        assertThrows(IllegalArgumentException::class.java) { registry.addMember(HouseholdId(9L), CitizenId(8L)) }
    }
}
