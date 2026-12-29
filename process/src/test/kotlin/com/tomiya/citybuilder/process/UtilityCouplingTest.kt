package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

/*
{
  "責務": { "UtilityCouplingTest": "停電によるポンプ停止・通電復旧時の定格復帰・変化なし時の冪等性を検証する" }
}
*/
final class UtilityCouplingTest {
    /*
    {
      "責務": { "powerOutageStopsPumpAndRestoreBringsItBack": "停電で上水・下水の供給が止まり、復旧で戻ることを確かめる" }
    }
    */
    @Test
    fun powerOutageStopsPumpAndRestoreBringsItBack() {
        val utilities = CityUtilities()
        val plant = BuildingId(1L)
        val pump = BuildingId(2L)
        val house = BuildingId(3L)
        val coupling = UtilityCoupling(utilities)

        utilities.network(UtilityKind.POWER).setSupply(plant, 50L)
        utilities.network(UtilityKind.POWER).setDemand(pump, 10L)
        utilities.network(UtilityKind.POWER).connect(plant, pump)

        coupling.registerPump(UtilityKind.WATER, pump, 30L)
        utilities.network(UtilityKind.WATER).setDemand(house, 10L)
        utilities.network(UtilityKind.WATER).connect(pump, house)

        assertEquals(emptyList<Pair<UtilityKind, BuildingId>>(), coupling.reconcile())
        assertEquals(UtilityLevel.AVAILABLE, utilities.network(UtilityKind.WATER).statusOf(house).level)

        // 停電
        utilities.network(UtilityKind.POWER).setSupply(plant, 0L)
        val stopped = coupling.reconcile()
        assertEquals(listOf(UtilityKind.WATER to pump), stopped)
        assertEquals(UtilityLevel.UNAVAILABLE, utilities.network(UtilityKind.WATER).statusOf(house).level)
        // 再実行しても変化なし（収束）
        assertEquals(emptyList<Pair<UtilityKind, BuildingId>>(), coupling.reconcile())

        // 復旧
        utilities.network(UtilityKind.POWER).setSupply(plant, 50L)
        val restored = coupling.reconcile()
        assertEquals(listOf(UtilityKind.WATER to pump), restored)
        assertEquals(UtilityLevel.AVAILABLE, utilities.network(UtilityKind.WATER).statusOf(house).level)
    }

    /*
    {
      "責務": { "rejectsPowerKindAndNegativeCapacity": "POWER 登録や負の定格供給量を拒否することを確かめる" }
    }
    */
    @Test
    fun rejectsPowerKindAndNegativeCapacity() {
        val coupling = UtilityCoupling(CityUtilities())
        assertThrows(IllegalArgumentException::class.java) { coupling.registerPump(UtilityKind.POWER, BuildingId(1L), 10L) }
        assertThrows(IllegalArgumentException::class.java) { coupling.registerPump(UtilityKind.WATER, BuildingId(1L), -1L) }
    }
}
