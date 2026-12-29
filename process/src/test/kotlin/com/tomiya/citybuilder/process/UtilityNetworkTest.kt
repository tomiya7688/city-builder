package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

/*
{
  "責務": { "UtilityNetworkTest": "UtilityNetwork の接続成分集計・切断・別系統分離・状態差分通知を検証する" },
  "処理": ["電力・上水・下水の各シナリオで供給状態と不足量を検証する"]
}
*/
final class UtilityNetworkTest {
    /*
    {
      "責務": { "isolatedDemandIsUnavailable": "供給設備に接続されていない需要建物は UNAVAILABLE になることを確かめる" }
    }
    */
    @Test
    fun isolatedDemandIsUnavailable() {
        val power = UtilityNetwork(UtilityKind.POWER)
        val house = BuildingId(1L)
        power.setDemand(house, 10L)

        val status = power.statusOf(house)
        assertEquals(UtilityLevel.UNAVAILABLE, status.level)
        assertEquals(0L, status.totalSupply)
        assertEquals(10L, status.totalDemand)
        assertEquals(10L, status.deficit)
    }

    /*
    {
      "責務": { "connectedSupplyMeetsDemand": "十分な供給設備と接続された建物は AVAILABLE になることを確かめる" }
    }
    */
    @Test
    fun connectedSupplyMeetsDemand() {
        val power = UtilityNetwork(UtilityKind.POWER)
        val plant = BuildingId(1L)
        val houseA = BuildingId(2L)
        val houseB = BuildingId(3L)
        power.setSupply(plant, 30L)
        power.setDemand(houseA, 10L)
        power.setDemand(houseB, 15L)
        power.connect(plant, houseA)
        power.connect(houseA, houseB)

        val status = power.statusOf(houseB)
        assertEquals(UtilityLevel.AVAILABLE, status.level)
        assertEquals(30L, status.totalSupply)
        assertEquals(25L, status.totalDemand)
        assertEquals(0L, status.deficit)
    }

    /*
    {
      "責務": { "partialSupplyIsLimitedWithDeficit": "供給が需要を下回る成分は LIMITED になり不足量を返すことを確かめる" }
    }
    */
    @Test
    fun partialSupplyIsLimitedWithDeficit() {
        val water = UtilityNetwork(UtilityKind.WATER)
        val pump = BuildingId(1L)
        val house = BuildingId(2L)
        water.setSupply(pump, 12L)
        water.setDemand(house, 20L)
        water.connect(pump, house)

        val status = water.statusOf(house)
        assertEquals(UtilityLevel.LIMITED, status.level)
        assertEquals(8L, status.deficit)
    }

    /*
    {
      "責務": { "disconnectSplitsComponentAndIsolatesOutage": "接続を切ると成分が分かれ、切り離された側だけ供給なしになることを確かめる" }
    }
    */
    @Test
    fun disconnectSplitsComponentAndIsolatesOutage() {
        val sewage = UtilityNetwork(UtilityKind.SEWAGE)
        val plant = BuildingId(1L)
        val houseA = BuildingId(2L)
        val houseB = BuildingId(3L)
        sewage.setSupply(plant, 50L)
        sewage.setDemand(houseA, 10L)
        sewage.setDemand(houseB, 10L)
        sewage.connect(plant, houseA)
        sewage.connect(houseA, houseB)

        sewage.disconnect(houseA, houseB)

        assertEquals(UtilityLevel.AVAILABLE, sewage.statusOf(houseA).level)
        assertEquals(UtilityLevel.UNAVAILABLE, sewage.statusOf(houseB).level)
        assertEquals(2, sewage.components().size)
    }

    /*
    {
      "責務": { "changedLevelsReportsOnlyAffectedNodes": "供給停止時に状態が変わった建物IDだけを差分で返すことを確かめる" }
    }
    */
    @Test
    fun changedLevelsReportsOnlyAffectedNodes() {
        val power = UtilityNetwork(UtilityKind.POWER)
        val plant = BuildingId(1L)
        val houseA = BuildingId(2L)
        val houseB = BuildingId(3L)
        power.setSupply(plant, 20L)
        power.setDemand(houseA, 10L)
        power.setDemand(houseB, 10L)
        power.connect(plant, houseA)
        power.connect(houseA, houseB)

        val before = mapOf(
            plant to UtilityLevel.AVAILABLE,
            houseA to UtilityLevel.AVAILABLE,
            houseB to UtilityLevel.AVAILABLE,
        )
        power.setSupply(plant, 0L)
        val diff = power.changedLevels(before)
        assertEquals(
            mapOf(
                plant to UtilityLevel.UNAVAILABLE,
                houseA to UtilityLevel.UNAVAILABLE,
                houseB to UtilityLevel.UNAVAILABLE,
            ),
            diff,
        )
    }

    /*
    {
      "責務": { "rejectsNegativeValuesAndSelfLoop": "負の供給・需要および自己接続を拒否することを確かめる" }
    }
    */
    @Test
    fun rejectsNegativeValuesAndSelfLoop() {
        val power = UtilityNetwork(UtilityKind.POWER)
        val node = BuildingId(1L)
        assertThrows(IllegalArgumentException::class.java) { power.setSupply(node, -1L) }
        assertThrows(IllegalArgumentException::class.java) { power.setDemand(node, -1L) }
        assertThrows(IllegalArgumentException::class.java) { power.connect(node, node) }
    }
}
