package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 建物の成長が、条件の回数・最大・資金・取り壊しの規則どおりに働くことを確認する
final class BuildingGrowthTest {

    /*
    {
      "責務": { "commercialLifecycle": "営業中の商業が一棟ある建物の状態を作る（テストの準備）" },
      "戻り値": { "lifecycle": "営業中の商業を持つ建物の状態" }
    }
    */
    private fun commercialLifecycle(): BuildingLifecycle {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(2L), PlotRect(CellPos(6, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(2L), ZoneUse.COMMERCIAL)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.COMMERCIAL, 0L, 10L, 0)
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        return lifecycle
    }

    // 需要バーが閾値以上の期間が必要数続くと一段上がり、費用が払われることを確認する
    @Test
    fun upgradesAfterRequiredPeriodsAndPaysCost() {
        val treasury = Treasury(500L)
        val growth = BuildingGrowth(commercialLifecycle(), treasury, thresholdBar = 60, requiredPeriods = 2, maxLevel = 3, upgradeCostBase = 100L)
        assertEquals(emptyList<BuildingId>(), growth.evaluate(mapOf(ZoneUse.COMMERCIAL to 70)))
        assertEquals(listOf(BuildingId(2L)), growth.evaluate(mapOf(ZoneUse.COMMERCIAL to 70)))
        assertEquals(2, growth.levelOf(BuildingId(2L)))
        assertEquals(400L, treasury.balance())
        assertEquals(10L, growth.scaled(BuildingId(2L), 5L))
    }

    // 条件が一度外れると回数が 0 に戻り、続けて満たさないと上がらないことを確認する
    @Test
    fun streakResetsWhenBarDrops() {
        val growth = BuildingGrowth(commercialLifecycle(), Treasury(1_000L), thresholdBar = 60, requiredPeriods = 2, maxLevel = 3, upgradeCostBase = 0L)
        growth.evaluate(mapOf(ZoneUse.COMMERCIAL to 70))
        growth.evaluate(mapOf(ZoneUse.COMMERCIAL to 10))
        assertEquals(emptyList<BuildingId>(), growth.evaluate(mapOf(ZoneUse.COMMERCIAL to 70)))
        assertEquals(1, growth.levelOf(BuildingId(2L)))
    }

    // 資金が足りない時と、最大のレベルに達した時は上がらないことを確認する
    @Test
    fun noUpgradeWhenFundsShortOrAtMax() {
        val poor = BuildingGrowth(commercialLifecycle(), Treasury(50L), thresholdBar = 0, requiredPeriods = 1, maxLevel = 3, upgradeCostBase = 100L)
        assertEquals(emptyList<BuildingId>(), poor.evaluate(mapOf(ZoneUse.COMMERCIAL to 100)))
        assertEquals(1, poor.levelOf(BuildingId(2L)))
        val capped = BuildingGrowth(commercialLifecycle(), Treasury(1_000L), thresholdBar = 0, requiredPeriods = 1, maxLevel = 1, upgradeCostBase = 1L)
        assertEquals(emptyList<BuildingId>(), capped.evaluate(mapOf(ZoneUse.COMMERCIAL to 100)))
    }

    // 不正な閾値・回数・最大レベル、範囲外のレベルと存在しない建物の復元は拒否されることを確認する
    @Test
    fun invalidSettingsAndRestoreAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            BuildingGrowth(commercialLifecycle(), Treasury(0L), thresholdBar = 101, requiredPeriods = 1, maxLevel = 1, upgradeCostBase = 0L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            BuildingGrowth(commercialLifecycle(), Treasury(0L), thresholdBar = 0, requiredPeriods = 0, maxLevel = 1, upgradeCostBase = 0L)
        }
        val growth = BuildingGrowth(commercialLifecycle(), Treasury(0L), thresholdBar = 0, requiredPeriods = 1, maxLevel = 2, upgradeCostBase = 0L)
        assertThrows(IllegalArgumentException::class.java) { growth.restoreState(mapOf(BuildingId(2L) to 3), emptyMap()) }
        assertThrows(IllegalArgumentException::class.java) { growth.restoreState(mapOf(BuildingId(9L) to 2), emptyMap()) }
    }
}
