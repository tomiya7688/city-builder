package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

/*
{
  "責務": { "CityResourcesTest": "資源の採取上限・枯渇・再生可能資源のみの回復を検証する" }
}
*/
final class CityResourcesTest {
    /*
    {
      "責務": { "extractsAndRegeneratesOnlyRenewableResources": "採取で残量が負にならず、再生が森林・農地のみに効くことを確かめる" }
    }
    */
    @Test
    fun extractsAndRegeneratesOnlyRenewableResources() {
        val resources = CityResources()
        val p1 = PlotId(1L)
        val p2 = PlotId(2L)
        resources.setReserve(p1, ResourceKind.ORE, 10L)
        resources.setReserve(p2, ResourceKind.FOREST, 10L)

        assertEquals(6L, resources.extract(p1, ResourceKind.ORE, 6L))
        assertEquals(4L, resources.extract(p1, ResourceKind.ORE, 10L))
        assertEquals(0L, resources.reserveOf(p1, ResourceKind.ORE))

        resources.extract(p2, ResourceKind.FOREST, 5L)
        resources.regenerateRenewable(3L)
        assertEquals(0L, resources.reserveOf(p1, ResourceKind.ORE))
        assertEquals(8L, resources.reserveOf(p2, ResourceKind.FOREST))
    }

    /*
    {
      "責務": { "rejectsNegativeAmounts": "負の資源量・採取量・再生量を拒否することを確かめる" }
    }
    */
    @Test
    fun rejectsNegativeAmounts() {
        val resources = CityResources()
        val plot = PlotId(1L)
        assertThrows(IllegalArgumentException::class.java) { resources.setReserve(plot, ResourceKind.OIL, -1L) }
        assertThrows(IllegalArgumentException::class.java) { resources.extract(plot, ResourceKind.OIL, -1L) }
        assertThrows(IllegalArgumentException::class.java) { resources.regenerateRenewable(-1L) }
    }
}
