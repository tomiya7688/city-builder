package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

/*
{
  "責務": { "DistrictPolicyTest": "地区政策の登録・建物所属・参照・未登録地区拒否を検証する" }
}
*/
final class DistrictPolicyTest {
    /*
    {
      "責務": { "assignsBuildingsAndResolvesPolicies": "地区政策を設定した建物を経由して政策を取得できることを確かめる" }
    }
    */
    @Test
    fun assignsBuildingsAndResolvesPolicies() {
        val registry = DistrictRegistry()
        val district = DistrictId(1L)
        val house = BuildingId(10L)
        val policy = DistrictPolicy(taxAdjustmentPercent = -2, ecoFriendly = true, priorityServices = true)

        assertNull(registry.policyForBuilding(house))
        registry.setPolicy(district, policy)
        registry.assignBuilding(house, district)

        assertEquals(district, registry.districtOf(house))
        assertEquals(policy, registry.policyForBuilding(house))
    }

    /*
    {
      "責務": { "rejectsUnknownDistrictAssignment": "未登録の地区への建物割り当てを拒否することを確かめる" }
    }
    */
    @Test
    fun rejectsUnknownDistrictAssignment() {
        val registry = DistrictRegistry()
        assertThrows(IllegalArgumentException::class.java) {
            registry.assignBuilding(BuildingId(1L), DistrictId(99L))
        }
    }
}
