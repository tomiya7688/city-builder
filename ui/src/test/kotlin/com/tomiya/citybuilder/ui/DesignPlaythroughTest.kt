package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.BuildingId
import com.tomiya.citybuilder.process.CellPos
import com.tomiya.citybuilder.process.CityWorld
import com.tomiya.citybuilder.process.GoodCategory
import com.tomiya.citybuilder.process.PlotId
import com.tomiya.citybuilder.process.PlotRect
import com.tomiya.citybuilder.process.ProductionRecipe
import com.tomiya.citybuilder.process.PurchaseQuantities
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.process.TerrainGrid
import com.tomiya.citybuilder.process.ZoneUse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// ゲームデザインの評価: 標準の操作を順に行い、遊びが成り立つかを数値で確かめる（AI を使わない）。
// 住民の入居がまだ自動で起きないため、税収が増えることは検査せず、設計書に未実装として残す
/*
{
  "責務": {
    "DesignPlaythroughTest": "標準の開始手順で、遊びが成り立つかを数値で確かめる（AI を使わない）"
  }
}
*/
final class DesignPlaythroughTest {

    /*
    {
      "責務": { "designCity": "設計の目標値（仮）で都市を作る" },
      "処理": ["建設費 100、住民税 5、事業税 20、財政の期間 1000 ミリ秒を入れる"],
      "戻り値": { "city": "組み立てた都市" },
      "補足": ["値は仮の設計目標。この検査は値そのものより、遊びの性質（破綻しない・増える）を守る"]
    }
    */
    private fun designCity(): CityWorld = CityWorld.create(
        clock = SimulationClock(),
        terrain = TerrainGrid(30, 20, emptySet()),
        recipes = listOf(ProductionRecipe(GoodCategory.INDUSTRIAL_MATERIAL, GoodCategory.DAILY_GOODS, 2L)),
        productionSlotUnits = 3L,
        purchaseQuantities = PurchaseQuantities(GoodCategory.entries.associateWith { 1L }),
        storeSlotUnits = 4L,
        economyPeriodMs = 1_000L,
        fiscalPeriodMs = 1_000L,
        taxPerResident = 5L,
        businessTaxPerBuilding = 20L,
        buildCost = 100L,
        notificationCapacity = 10,
        startingFunds = 1_000L,
    )

    /*
    {
      "責務": { "playOpeningMoves": "道路を引き、区画を置き、住宅を一棟建てる（標準の開始手順）" },
      "戻り値": { "runner": "手順を終えた操作の実行器" }
    }
    */
    private fun playOpeningMoves(city: CityWorld): OperationRunner {
        val runner = OperationRunner(city)
        runner.run(RoadOperation(CellPos(0, 5), CellPos(20, 5)))
        runner.run(PlotOperation(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2)))
        runner.run(ZoneOperation(PlotId(1L), ZoneUse.RESIDENTIAL))
        runner.run(BuildOperation(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, durationMs = 5_000L, capacity = 4))
        return runner
    }

    /*
    {
      "責務": { "openingBuildingIsOperatingWithinTenSeconds": "最初の住宅が 10 秒（論理時間）以内に操業を始める" }
    }
    */
    @Test
    fun openingBuildingIsOperatingWithinTenSeconds() {
        val city = designCity()
        val runner = playOpeningMoves(city)
        runner.advanceSteps(10)
        assertTrue(
            city.parts.lifecycle.countOperating(ZoneUse.RESIDENTIAL) >= 1,
            "最初の住宅が 10 秒以内に操業しません（遊びの立ち上がりが遅すぎる）",
        )
    }

    /*
    {
      "責務": { "treasuryNeverGoesNegativeInOpeningPlay": "最初の一分の間、残高が負にならない（財政が破綻しない）" }
    }
    */
    @Test
    fun treasuryNeverGoesNegativeInOpeningPlay() {
        val city = designCity()
        playOpeningMoves(city)
        val runner = OperationRunner(city)
        repeat(60) {
            runner.advanceSteps(1)
            assertTrue(
                city.parts.treasury.balance() >= 0L,
                "時刻 ${city.parts.clock.tick} ms で残高が負になりました（財政が破綻する）",
            )
        }
    }
}
