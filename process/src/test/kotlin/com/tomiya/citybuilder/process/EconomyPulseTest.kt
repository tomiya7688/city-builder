package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 経済の期間が締まるたびに、工業の製造と店舗への補充が時刻から決まる回数だけ行われることを確かめる
final class EconomyPulseTest {

    // 工業（敷地1）・商業（敷地2）・住宅（敷地3）を建て、時刻を進める都市の部品を作る
    private final class Fixture(storeSlotUnits: Long) {
        val parts = WorldParts.empty(SimulationClock(), GroupRegistry(), EventQueue(), TerrainGrid(30, 20, emptySet()))
        val inventory = InventoryLedger()
        val lifecycle = parts.lifecycle
        val runner: WorldStepRunner

        init {
            parts.layout.placeRoad(CellPos(0, 5), CellPos(20, 5))
            parts.layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
            parts.layout.placePlot(PlotId(2L), PlotRect(CellPos(7, 6), 2, 2))
            parts.layout.placePlot(PlotId(3L), PlotRect(CellPos(11, 6), 2, 2))
            parts.zoning.setZone(PlotId(1L), ZoneUse.INDUSTRIAL)
            parts.zoning.setZone(PlotId(2L), ZoneUse.COMMERCIAL)
            parts.zoning.setZone(PlotId(3L), ZoneUse.RESIDENTIAL)
            lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.INDUSTRIAL, 0L, 10L, 0)
            lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.COMMERCIAL, 0L, 10L, 0)
            lifecycle.start(BuildingId(3L), PlotId(3L), ZoneUse.RESIDENTIAL, 0L, 10L, 4)
            // 材料を工業に置く（原料二つで製品一つ、枠は3）
            inventory.deposit(BuildingId(1L), GoodCategory.INDUSTRIAL_MATERIAL, 10L)
            val manufacturing = Manufacturing(
                lifecycle,
                inventory,
                listOf(ProductionRecipe(GoodCategory.INDUSTRIAL_MATERIAL, GoodCategory.DAILY_GOODS, 2L)),
                productionSlotUnits = 3L,
            )
            // 住民は日用品だけを一人一つ買う（住民は素材を買わない。既定値と同じ考え方）。住民は四人
            val purchases = PurchasePlan(
                lifecycle,
                inventory,
                storeSlotUnits = storeSlotUnits,
                quantities = PurchaseQuantities(GoodCategory.entries.associateWith { if (it == GoodCategory.DAILY_GOODS) 1L else 0L }),
            )
            val pulse = EconomyPulse(lifecycle, inventory, manufacturing, purchases, storeSlotUnits, periodMs = 10L)
            runner = WorldStepRunner(parts, NotificationLog(10), null, 1_000L, pulse)
        }

        // 完成のあとに住民を四人入れる（住宅は稼働でなければ住めない）
        fun settleResidents() {
            for (i in 1L..4L) lifecycle.assignResident(BuildingId(3L), CitizenId(i))
        }
    }

    // 期間が二つ締まると製造は二回、補充は店舗の枠まで行われることを確認する
    @Test
    fun productionAndRestockRunOncePerSettledPeriod() {
        val fixture = Fixture(storeSlotUnits = 4L)
        fixture.runner.advanceTo(10L)
        fixture.settleResidents()
        // 最初の期間（0〜10）は締まったが、完成前なので製造も補充もない
        assertEquals(0L, fixture.inventory.stockAt(BuildingId(2L), GoodCategory.DAILY_GOODS))
        fixture.runner.advanceTo(20L)
        // 一回目の製造は3個。住民四人分の需要4に対し在庫は3しか無いので、店舗に3個入る
        assertEquals(3L, fixture.inventory.stockAt(BuildingId(2L), GoodCategory.DAILY_GOODS))
        assertEquals(0L, fixture.inventory.stockAt(BuildingId(1L), GoodCategory.DAILY_GOODS))
        // 原料は一回目の製造で六個（製品三個分）使われ、四個残る
        assertEquals(4L, fixture.inventory.stockAt(BuildingId(1L), GoodCategory.INDUSTRIAL_MATERIAL))
        fixture.runner.advanceTo(30L)
        // 二回目の製造は原料4から2個。店舗は四個まで補充され、工業に1個残る
        assertEquals(4L, fixture.inventory.stockAt(BuildingId(2L), GoodCategory.DAILY_GOODS))
        assertEquals(1L, fixture.inventory.stockAt(BuildingId(1L), GoodCategory.DAILY_GOODS))
    }

    // 期間の途中では製造も補充もないことを確認する（期間は締まってから動く）
    @Test
    fun nothingHappensInsideAPeriod() {
        val fixture = Fixture(storeSlotUnits = 4L)
        fixture.runner.advanceTo(10L)
        fixture.settleResidents()
        fixture.runner.advanceTo(19L)
        assertEquals(0L, fixture.inventory.stockAt(BuildingId(1L), GoodCategory.DAILY_GOODS))
        assertEquals(0L, fixture.inventory.stockAt(BuildingId(2L), GoodCategory.DAILY_GOODS))
        assertEquals(10L, fixture.inventory.stockAt(BuildingId(1L), GoodCategory.INDUSTRIAL_MATERIAL))
    }

    // 店舗の枠を超えては補充されず、余った製品は工業に残ることを確認する
    @Test
    fun restockNeverExceedsTheStoreSlot() {
        val fixture = Fixture(storeSlotUnits = 2L)
        fixture.runner.advanceTo(10L)
        fixture.settleResidents()
        fixture.runner.advanceTo(20L)
        // 店舗の枠は2。製造した3個のうち2個だけが店舗へ入り、1個は工業に残る
        assertEquals(2L, fixture.inventory.stockAt(BuildingId(2L), GoodCategory.DAILY_GOODS))
        assertEquals(1L, fixture.inventory.stockAt(BuildingId(1L), GoodCategory.DAILY_GOODS))
    }

    // 期間が1未満、店舗の枠が負の設定は拒否されることを確認する
    @Test
    fun invalidPulseSettingsAreRejected() {
        val fixture = Fixture(storeSlotUnits = 2L)
        val manufacturing = Manufacturing(fixture.lifecycle, fixture.inventory, emptyList(), productionSlotUnits = 1L)
        val purchases = PurchasePlan(
            fixture.lifecycle,
            fixture.inventory,
            storeSlotUnits = 2L,
            quantities = PurchaseQuantities(GoodCategory.entries.associateWith { 1L }),
        )
        assertThrows(IllegalArgumentException::class.java) {
            EconomyPulse(fixture.lifecycle, fixture.inventory, manufacturing, purchases, 2L, periodMs = 0L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            EconomyPulse(fixture.lifecycle, fixture.inventory, manufacturing, purchases, -1L, periodMs = 10L)
        }
    }
}
