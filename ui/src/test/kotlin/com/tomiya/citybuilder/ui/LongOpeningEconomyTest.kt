package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.BuildingId
import com.tomiya.citybuilder.process.CellPos
import com.tomiya.citybuilder.process.CityWorld
import com.tomiya.citybuilder.process.GoodCategory
import com.tomiya.citybuilder.process.PlotId
import com.tomiya.citybuilder.process.PlotRect
import com.tomiya.citybuilder.process.PopulationRules
import com.tomiya.citybuilder.process.ProductionRecipe
import com.tomiya.citybuilder.process.PurchaseQuantities
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.process.TerrainGrid
import com.tomiya.citybuilder.process.ZoneUse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 長い開始局面の経済検査: 設計の目標値（バランスの値）で 10 期間（10 分）進め、残高の破綻と回収（黒字化）を数値で確かめる（AI を使わない）。
// 住民の入居は勤務先（稼働中の非住宅）が無いと起きないため、商業の建物を一棟加えて雇用を作る
/*
{
  "責務": {
    "LongOpeningEconomyTest": "設計の目標値で長めの開始局面を進め、残高が負にならず、期間ごとの税収で回収できるかを数値で確かめる（AI を使わない）"
  },
  "補足": [
    "値は設計の目標（config/city-builder.balance.example と CityBalanceReader の既定値に合わせる）",
    "1 期間 = 60 秒（fiscalPeriodMs = 60_000）、1 歩 = 1 秒（既定の stepMillis）"
  ]
}
*/
final class LongOpeningEconomyTest {

    /*
    {
      "責務": { "designCity": "設計の目標値（バランスの値）で都市を作る" },
      "処理": [
        "残高の開始 1500、建設費 500、住民税 25、事業税 20、維持費 5 を入れる",
        "財政の期間 60000 ミリ秒、住民の到着 2 人／期間、雇用 10 人／棟を入れる"
      ],
      "戻り値": { "city": "組み立てた都市" },
      "補足": ["PopulationRules の到着は既定が 0 のため、設計の値 2 を明示して渡す"]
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
        fiscalPeriodMs = 60_000L,
        taxPerResident = 25L,
        businessTaxPerBuilding = 20L,
        upkeepPerBuilding = 5L,
        buildCost = 500L,
        notificationCapacity = 10,
        startingFunds = 1_500L,
        population = PopulationRules(jobsPerBuilding = 10, arrivalsPerPeriod = 2),
    )

    /*
    {
      "責務": { "playOpeningMoves": "道路を引き、住宅と商業の区画を置いて建て、標準の開始手順を終える" },
      "処理": [
        "道路を一本引く",
        "住宅の区画を置いて用途を決め、住宅を一棟建てる（DesignPlaythroughTest と同じ）",
        "商業の区画を置いて用途を決め、商業を一棟建てる（勤務先を作り、住民の入居を起こす）"
      ],
      "戻り値": { "runner": "手順を終えた操作の実行器" }
    }
    */
    private fun playOpeningMoves(city: CityWorld): OperationRunner {
        val runner = OperationRunner(city)
        runner.run(RoadOperation(CellPos(0, 5), CellPos(20, 5)))
        runner.run(PlotOperation(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2)))
        runner.run(ZoneOperation(PlotId(1L), ZoneUse.RESIDENTIAL))
        runner.run(BuildOperation(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, durationMs = 5_000L, capacity = 4))
        // 商業は勤務先になる。住民は勤務先の雇用が空いている時だけ来るため、住宅と同じ道路沿いに置く
        runner.run(PlotOperation(PlotId(2L), PlotRect(CellPos(8, 6), 2, 2)))
        runner.run(ZoneOperation(PlotId(2L), ZoneUse.COMMERCIAL))
        runner.run(BuildOperation(BuildingId(2L), PlotId(2L), ZoneUse.COMMERCIAL, durationMs = 5_000L, capacity = 4))
        return runner
    }

    /*
    {
      "責務": { "residentCount": "都市の住宅に住んでいる住民の合計を数える" },
      "引数": { "city": "数える都市" },
      "戻り値": { "count": "住民の数" },
      "副作用": { "なし": "問い合わせだけを行う" }
    }
    */
    private fun residentCount(city: CityWorld): Int =
        city.parts.lifecycle.exportBuildings()
            .filter { it.use == ZoneUse.RESIDENTIAL }
            .sumOf { it.residents.size }

    /*
    {
      "責務": { "playPeriods": "期間ごとに一度止めて、残高と住民の数を記録しながら、指定の期間の数だけ進める" },
      "処理": [
        "一期間の歩数（期間の長さ ÷ 1 歩の長さ）を求める",
        "期間ごとに歩数を進め、期間の終わりの残高と住民の数を一組ずつ記録する"
      ],
      "引数": {
        "runner": "進める操作の実行器",
        "city": "残高と住民を読む都市",
        "periods": "進める期間の数"
      },
      "戻り値": { "balances": "期間の終わりごとの残高（先頭は期間 1 の終わり）", "residents": "期間の終わりごとの住民の数" }
    }
    */
    private fun playPeriods(runner: OperationRunner, city: CityWorld, periods: Int): Pair<List<Long>, List<Int>> {
        // 一期間 = 60 秒、一歩 = 1 秒なので 60 歩で一期間が終わる
        val stepsPerPeriod = 60_000L / 1_000L
        val balances = mutableListOf<Long>()
        val residents = mutableListOf<Int>()
        repeat(periods) {
            runner.advanceSteps(stepsPerPeriod)
            balances += city.parts.treasury.balance()
            residents += residentCount(city)
        }
        return balances to residents
    }

    /*
    {
      "責務": { "openingPaysBackAfterTenPeriods": "10 期間の間、残高が負にならず、建設後の残高より最後の残高が大きい（回収できる）" }
    }
    */
    @Test
    fun openingPaysBackAfterTenPeriods() {
        val city = designCity()
        val runner = playOpeningMoves(city)
        val balanceAfterBuild = city.parts.treasury.balance()
        val (balances, _) = playPeriods(runner, city, periods = 10)
        // 期間の終わりごとに残高が負でないことを確かめる
        balances.forEachIndexed { index, balance ->
            assertTrue(balance >= 0L, "期間 ${index + 1} の終わりで残高が負になりました: $balance")
        }
        val finalBalance = balances.last()
        assertTrue(
            finalBalance > balanceAfterBuild,
            "10 期間後の残高が建設直後を上回りません（回収できない）: 建設直後 $balanceAfterBuild、10 期間後 $finalBalance、期間ごとの残高 $balances",
        )
    }

    /*
    {
      "責務": { "residentMovesInByPeriodFive": "期間 5 の終わりまでに、住民が一人以上入居する（勤務先があれば到着する）" }
    }
    */
    @Test
    fun residentMovesInByPeriodFive() {
        val city = designCity()
        val runner = playOpeningMoves(city)
        val (_, residents) = playPeriods(runner, city, periods = 5)
        assertTrue(
            residents.last() >= 1,
            "期間 5 の終わりまでに住民が入居しません（勤務先の雇用か到着の仕組みが動いていない）: 期間ごとの住民 $residents",
        )
    }
}
