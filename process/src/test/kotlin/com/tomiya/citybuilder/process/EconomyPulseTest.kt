package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 経済の期間が締まるたびに、工業の製造と店舗への補充が時刻から決まる回数だけ行われることを確かめる
final class EconomyPulseTest {

    /*
    {
      "責務": { "Fixture": "工業・商業・住宅を建て、経済の期間で動く都市の部品を作る" },
      "フィールド": {
        "parts": "都市の部品",
        "inventory": "在庫の台帳",
        "lifecycle": "建物の状態",
        "runner": "時刻を進める役（経済の期間を含む）"
      },
      "処理": ["敷地と建物を用意する", "原料を工業に置く", "製造・購買・経済を組み立てる"],
      "補足": ["住民は四人、原料は一〇個、製品は二個の原料で一個"]
    }
    */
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

    /*
    {
      "責務": { "settleResidents": "完成のあとに、住宅へ住民を四人入れる" },
      "処理": ["住民の番号1から4まで、住宅に入れる"],
      "副作用": { "lifecycle": "住民の記録が増える" },
      "エラー": { "IllegalArgumentException": "住宅が稼働でない" }
    }
    */
        fun settleResidents() {
            for (i in 1L..4L) lifecycle.assignResident(BuildingId(3L), CitizenId(i))
        }
    }

    /*
    {
      "責務": { "productionAndRestockRunOncePerSettledPeriod": "期間が締まるたびに製造と補充が一回ずつ行われることを確かめる" },
      "処理": ["完成まで進め、住民を入れる", "期間ごとに進めて在庫の変化を確かめる"],
      "エラー": {},
      "補足": ["完成前の期間では製造も補充もしない"]
    }
    */
    @Test
    fun productionAndRestockRunOncePerSettledPeriod() {
        val fixture = Fixture(storeSlotUnits = 4L)
        fixture.runner.advanceTo(10L)
        fixture.settleResidents()
        // 最初の期間（0〜10）は締まったが、完成前なので製造も補充もない
        assertEquals(0L, fixture.inventory.stockAt(BuildingId(2L), GoodCategory.DAILY_GOODS))
        fixture.runner.advanceTo(20L)
        // 一回目の製造は3個。住民四人分の需要4に対し在庫は3しか無いので、3個を出荷する（輸送中）
        assertEquals(0L, fixture.inventory.stockAt(BuildingId(2L), GoodCategory.DAILY_GOODS))
        assertEquals(3L, fixture.inventory.inTransit(GoodCategory.DAILY_GOODS))
        assertEquals(0L, fixture.inventory.stockAt(BuildingId(1L), GoodCategory.DAILY_GOODS))
        // 原料は一回目の製造で六個（製品三個分）使われ、四個残る
        assertEquals(4L, fixture.inventory.stockAt(BuildingId(1L), GoodCategory.INDUSTRIAL_MATERIAL))
        fixture.runner.advanceTo(30L)
        // 前の期間の3個が店舗に届き、二回目の製造の2個のうち1個を出荷する（店舗の需要は4）
        assertEquals(3L, fixture.inventory.stockAt(BuildingId(2L), GoodCategory.DAILY_GOODS))
        assertEquals(1L, fixture.inventory.inTransit(GoodCategory.DAILY_GOODS))
        assertEquals(1L, fixture.inventory.stockAt(BuildingId(1L), GoodCategory.DAILY_GOODS))
    }

    /*
    {
      "責務": { "severalPeriodsInOneAdvanceRunEachPeriod": "一度の進行で複数の期間が締まっても、期間の数だけ製造と補充が行われることを確かめる" },
      "処理": ["完成の時刻まで進めて住民を入れ、三十まで一度に進める", "二期間分の製造と補充の結果を確かめる"],
      "補足": ["締めは期間ごとに一回ずつ行われる"]
    }
    */
    @Test
    fun severalPeriodsInOneAdvanceRunEachPeriod() {
        val fixture = Fixture(storeSlotUnits = 4L)
        fixture.runner.advanceTo(10L)
        fixture.settleResidents()
        fixture.runner.advanceTo(30L)
        assertEquals(3L, fixture.inventory.stockAt(BuildingId(2L), GoodCategory.DAILY_GOODS))
        assertEquals(1L, fixture.inventory.stockAt(BuildingId(1L), GoodCategory.DAILY_GOODS))
    }

    /*
    {
      "責務": { "shipmentArrivesNextPeriodWithoutDoubleCounting": "出荷した商品は次の期間で届き、在庫・輸送中・工業の合計が製造の数と一致することを確かめる" },
      "処理": ["二期間進め、各時点で三か所の合計を確かめる", "輸送中を在庫に二重に数えないことを確かめる"],
      "補足": ["製造は一期間目に3個、二期間目に2個。合計は5個"]
    }
    */
    @Test
    fun shipmentArrivesNextPeriodWithoutDoubleCounting() {
        val fixture = Fixture(storeSlotUnits = 4L)
        fixture.runner.advanceTo(10L)
        fixture.settleResidents()
        fixture.runner.advanceTo(20L)
        val daily = GoodCategory.DAILY_GOODS
        assertEquals(3L, fixture.inventory.inTransit(daily) + fixture.inventory.stockAt(BuildingId(1L), daily))
        fixture.runner.advanceTo(30L)
        // 五個の製造のうち、店舗三個・輸送中一個・工業一個（合計五個）
        val total = fixture.inventory.stockAt(BuildingId(1L), daily) +
            fixture.inventory.stockAt(BuildingId(2L), daily) + fixture.inventory.inTransit(daily)
        assertEquals(5L, total)
    }

    /*
    {
      "責務": { "nothingHappensInsideAPeriod": "期間の途中では製造も補充もしないことを確かめる" },
      "処理": ["期間の途中まで進め、在庫が変わらないことを確かめる"],
      "補足": ["期間は締まってから動く"]
    }
    */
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

    /*
    {
      "責務": { "restockNeverExceedsTheStoreSlot": "店舗の枠を超えて補充されず、余った製品が工業に残ることを確かめる" },
      "処理": ["枠を二にして一期間進める", "店舗の在庫と工業の在庫を確かめる"],
      "補足": ["在庫は失われない（残りは工業に残る）"]
    }
    */
    @Test
    fun restockNeverExceedsTheStoreSlot() {
        val fixture = Fixture(storeSlotUnits = 2L)
        fixture.runner.advanceTo(10L)
        fixture.settleResidents()
        fixture.runner.advanceTo(20L)
        // 店舗の枠は2。製造した3個のうち2個だけを出荷し（届くのは次の期間）、1個は工業に残る
        assertEquals(0L, fixture.inventory.stockAt(BuildingId(2L), GoodCategory.DAILY_GOODS))
        assertEquals(2L, fixture.inventory.inTransit(GoodCategory.DAILY_GOODS))
        assertEquals(1L, fixture.inventory.stockAt(BuildingId(1L), GoodCategory.DAILY_GOODS))
        fixture.runner.advanceTo(30L)
        // 次の期間で二個が届き、店舗の枠の二を超えない
        assertEquals(2L, fixture.inventory.stockAt(BuildingId(2L), GoodCategory.DAILY_GOODS))
    }

    /*
    {
      "責務": { "invalidPulseSettingsAreRejected": "期間が1未満、店舗の枠が負の設定が拒否されることを確かめる" },
      "処理": ["期間0と枠-1で生成を試し、例外を確かめる"],
      "エラー": { "IllegalArgumentException": "期待どおり発生する" }
    }
    */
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
