package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 加工が原料を使い製品を入れ、原料が足りない分は作らず、在庫を負にしないことを確認する
final class ManufacturingTest {

    /*
    {
      "責務": { "factoryLifecycle": "営業中の工場が一棟ある建物の状態を作る（テストの準備）" },
      "戻り値": { "lifecycle": "営業中の工場を持つ建物の状態" }
    }
    */
    private fun factoryLifecycle(): BuildingLifecycle {
        val layout = CityLayout(TerrainGrid(20, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(2L), PlotRect(CellPos(6, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(2L), ZoneUse.INDUSTRIAL)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.INDUSTRIAL, 0L, 10L, 0)
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        return lifecycle
    }

    // 工業素材 4 を建材 1 に変える式（原料 4 で製品 1）を、枠 10 の工場が一歩で行い、原料が減ることを確認する
    @Test
    fun recipeTurnsInputIntoOutputWithinSlot() {
        val ledger = InventoryLedger()
        ledger.deposit(BuildingId(2L), GoodCategory.INDUSTRIAL_MATERIAL, 10L)
        val manufacturing = Manufacturing(
            factoryLifecycle(),
            ledger,
            listOf(ProductionRecipe(GoodCategory.INDUSTRIAL_MATERIAL, GoodCategory.BUILDING_MATERIAL, inputPerOutput = 4L)),
            productionSlotUnits = 10L,
        )
        assertEquals(2L, manufacturing.runStep())
        assertEquals(2L, ledger.stockAt(BuildingId(2L), GoodCategory.BUILDING_MATERIAL))
        assertEquals(2L, ledger.stockAt(BuildingId(2L), GoodCategory.INDUSTRIAL_MATERIAL))
    }

    // 原料が式の一単位に足りなければ作らず、在庫は負にならないことを確認する
    @Test
    fun insufficientInputProducesNothingAndNeverGoesNegative() {
        val ledger = InventoryLedger()
        ledger.deposit(BuildingId(2L), GoodCategory.INDUSTRIAL_MATERIAL, 3L)
        val manufacturing = Manufacturing(
            factoryLifecycle(),
            ledger,
            listOf(ProductionRecipe(GoodCategory.INDUSTRIAL_MATERIAL, GoodCategory.BUILDING_MATERIAL, inputPerOutput = 4L)),
            productionSlotUnits = 10L,
        )
        assertEquals(0L, manufacturing.runStep())
        assertEquals(3L, ledger.stockAt(BuildingId(2L), GoodCategory.INDUSTRIAL_MATERIAL))
        assertEquals(0L, ledger.stockAt(BuildingId(2L), GoodCategory.BUILDING_MATERIAL))
    }

    // 在庫の台帳は、在庫より多く使おうとすると拒否し、数量が 1 未満なら拒否することを確認する
    @Test
    fun consumeRejectsShortageAndNonPositiveAmount() {
        val ledger = InventoryLedger()
        ledger.deposit(BuildingId(2L), GoodCategory.FUEL, 2L)
        assertThrows(IllegalArgumentException::class.java) { ledger.consume(BuildingId(2L), GoodCategory.FUEL, 3L) }
        assertThrows(IllegalArgumentException::class.java) { ledger.consume(BuildingId(2L), GoodCategory.FUEL, 0L) }
        ledger.consume(BuildingId(2L), GoodCategory.FUEL, 2L)
        assertEquals(0L, ledger.stockAt(BuildingId(2L), GoodCategory.FUEL))
    }

    // 式の原料と製品が同じ商品なら拒否することを確認する
    @Test
    fun recipeMustChangeGood() {
        assertThrows(IllegalArgumentException::class.java) {
            ProductionRecipe(GoodCategory.FUEL, GoodCategory.FUEL, inputPerOutput = 1L)
        }
    }
}
