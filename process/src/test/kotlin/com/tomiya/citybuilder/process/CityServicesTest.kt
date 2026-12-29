package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

/*
{
  "責務": { "CityServicesTest": "CityServices の能力登録・削除・不足計算・レベル判定・負値拒否を検証する" }
}
*/
final class CityServicesTest {
    /*
    {
      "責務": { "evaluatesAvailableLimitedAndUnavailable": "需要に対する能力の過不足が正しく判定されることを確かめる" }
    }
    */
    @Test
    fun evaluatesAvailableLimitedAndUnavailable() {
        val services = CityServices()
        val clinic = BuildingId(1L)
        val station = BuildingId(2L)

        // 需要0なら施設なしでも AVAILABLE
        assertEquals(UtilityLevel.AVAILABLE, services.status(PublicServiceKind.HEALTH).level)

        services.setDemand(PublicServiceKind.HEALTH, 20L)
        assertEquals(UtilityLevel.UNAVAILABLE, services.status(PublicServiceKind.HEALTH).level)

        services.setFacilityCapacity(PublicServiceKind.HEALTH, clinic, 15L)
        val limited = services.status(PublicServiceKind.HEALTH)
        assertEquals(UtilityLevel.LIMITED, limited.level)
        assertEquals(5L, limited.deficit)

        services.setFacilityCapacity(PublicServiceKind.POLICE, station, 30L)
        services.setDemand(PublicServiceKind.POLICE, 10L)
        assertEquals(UtilityLevel.AVAILABLE, services.status(PublicServiceKind.POLICE).level)

        services.removeFacility(clinic)
        assertEquals(UtilityLevel.UNAVAILABLE, services.status(PublicServiceKind.HEALTH).level)
        assertEquals(4, services.allStatuses().size)
    }

    /*
    {
      "責務": { "rejectsNegativeCapacityAndDemand": "負の処理能力と需要を拒否することを確かめる" }
    }
    */
    @Test
    fun rejectsNegativeCapacityAndDemand() {
        val services = CityServices()
        assertThrows(IllegalArgumentException::class.java) { services.setFacilityCapacity(PublicServiceKind.FIRE, BuildingId(1L), -1L) }
        assertThrows(IllegalArgumentException::class.java) { services.setDemand(PublicServiceKind.WASTE, -1L) }
    }
}
