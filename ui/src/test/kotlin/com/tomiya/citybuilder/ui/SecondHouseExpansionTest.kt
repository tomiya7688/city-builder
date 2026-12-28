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

// 住宅と商業を一棟ずつ増やした後の経済検査: 設計の目標値で 10 期間進め、住民が単独の住宅の上限 4 を超えて増えること、残高が負にならないことを数値で確かめる（AI を使わない）。
// 建設には残高が建設費以上必要なため、二棟目の商業は残高が足りる最初の期間の終わりに置く
/*
{
  "責務": {
    "SecondHouseExpansionTest": "二棟目の住宅と商業を加えた都市を 10 期間進め、住民が単独の住宅の上限を超えること、残高が負にならないことを確かめる（AI を使わない）"
  },
  "補足": [
    "値は LongOpeningEconomyTest と同じ設計の目標値（config/city-builder.balance.example と CityBalanceReader の既定値に合わせる）",
    "1 期間 = 60 秒（fiscalPeriodMs = 60_000）、1 歩 = 1 秒（既定の stepMillis）"
  ]
}
*/
final class SecondHouseExpansionTest {

    /*
    {
      "責務": { "designCity": "設計の目標値（バランスの値）で都市を作る" },
      "処理": [
        "残高の開始 1500、建設費 500、住民税 25、事業税 20、維持費 5 を入れる",
        "財政の期間 60000 ミリ秒、住民の到着 2 人／期間、雇用 10 人／棟を入れる"
      ],
      "戻り値": { "city": "組み立てた都市" },
      "補足": ["LongOpeningEconomyTest と同じ値。PopulationRules の到着は既定が 0 のため、設計の値 2 を明示して渡す"]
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
      "責務": { "playOpeningMoves": "道路を引き、住宅・商業の一棟目と、住宅の二棟目を建て、商業の二棟目の区画を用途まで決めておく" },
      "処理": [
        "道路を一本引く",
        "住宅の一棟目を建てる（LongOpeningEconomyTest と同じ）",
        "商業の一棟目を建てる（勤務先を作り、住民の入居を起こす）",
        "住宅の二棟目を、一棟目の隣の区画に建てる（期間 0）",
        "商業の二棟目の区画を置き、用途を決める（建設は残高が足りる期間まで待つ）"
      ],
      "引数": { "city": "操作する都市" },
      "戻り値": { "runner": "手順を終えた操作の実行器" }
    }
    */
    private fun playOpeningMoves(city: CityWorld): OperationRunner {
        val runner = OperationRunner(city)
        runner.run(RoadOperation(CellPos(0, 5), CellPos(20, 5)))
        runner.run(PlotOperation(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2)))
        runner.run(ZoneOperation(PlotId(1L), ZoneUse.RESIDENTIAL))
        runner.run(BuildOperation(BuildingId(1L), PlotId(1L), ZoneUse.RESIDENTIAL, durationMs = 5_000L, capacity = 4))
        runner.run(PlotOperation(PlotId(2L), PlotRect(CellPos(8, 6), 2, 2)))
        runner.run(ZoneOperation(PlotId(2L), ZoneUse.COMMERCIAL))
        runner.run(BuildOperation(BuildingId(2L), PlotId(2L), ZoneUse.COMMERCIAL, durationMs = 5_000L, capacity = 4))
        // 二棟目の住宅は期間 0 に建てる（残高は 1500 - 500 × 3 = 0 になる）
        runner.run(PlotOperation(PlotId(3L), PlotRect(CellPos(13, 6), 2, 2)))
        runner.run(ZoneOperation(PlotId(3L), ZoneUse.RESIDENTIAL))
        runner.run(BuildOperation(BuildingId(3L), PlotId(3L), ZoneUse.RESIDENTIAL, durationMs = 5_000L, capacity = 4))
        // 二棟目の商業は区画と用途だけ先に決め、建設は残高が建設費以上になってから行う
        runner.run(PlotOperation(PlotId(4L), PlotRect(CellPos(17, 6), 2, 2)))
        runner.run(ZoneOperation(PlotId(4L), ZoneUse.COMMERCIAL))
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
      "責務": { "playExpansionPeriods": "期間ごとに一度止めて、二棟目の商業を残高が足りた最初の期間に建て、残高と住民の数を記録しながら進める" },
      "処理": [
        "一期間の歩数（期間の長さ ÷ 1 歩の長さ）を求める",
        "期間ごとに歩数を進め、二棟目の商業が未建設で残高が建設費以上なら建てる",
        "期間の終わりの残高と住民の数を一組ずつ記録し、表として System.out に出す"
      ],
      "引数": {
        "runner": "進める操作の実行器",
        "city": "残高と住民を読む都市",
        "periods": "進める期間の数"
      },
      "戻り値": { "balances": "期間の終わりごとの残高（先頭は期間 1 の終わり）", "residents": "期間の終わりごとの住民の数" },
      "副作用": { "city": "期間を進め、二棟目の商業を建てることがある", "System.out": "期間・住民・残高の表を出す" }
    }
    */
    private fun playExpansionPeriods(runner: OperationRunner, city: CityWorld, periods: Int): Pair<List<Long>, List<Int>> {
        // 一期間 = 60 秒、一歩 = 1 秒なので 60 歩で一期間が終わる
        val stepsPerPeriod = 60_000L / 1_000L
        // 建設費は設計の値 500（残高がこれ以上あれば建設を始められる）
        val buildCost = 500L
        val balances = mutableListOf<Long>()
        val residents = mutableListOf<Int>()
        println("期間 | 住民 | 残高")
        repeat(periods) { index ->
            runner.advanceSteps(stepsPerPeriod)
            // 二棟目の商業は、残高が建設費以上になった最初の期間の終わりに建てる（建つまで毎期間試す）
            if (city.parts.lifecycle.buildingOf(BuildingId(4L)) == null && city.parts.treasury.balance() >= buildCost) {
                runner.run(BuildOperation(BuildingId(4L), PlotId(4L), ZoneUse.COMMERCIAL, durationMs = 5_000L, capacity = 4))
            }
            val balance = city.parts.treasury.balance()
            val resident = residentCount(city)
            balances += balance
            residents += resident
            println("${index + 1} | $resident | $balance")
        }
        return balances to residents
    }

    /*
    {
      "責務": { "runExpansion": "二棟目を加えた都市を組み、10 期間進めた結果を返す" },
      "戻り値": { "result": "期間ごとの残高と住民の数" },
      "副作用": { "System.out": "期間・住民・残高の表を出す" }
    }
    */
    private fun runExpansion(): Pair<List<Long>, List<Int>> {
        val city = designCity()
        val runner = playOpeningMoves(city)
        return playExpansionPeriods(runner, city, periods = 10)
    }

    /*
    {
      "責務": { "residentsExceedSingleHouseCapAfterExpansion": "二棟目の住宅を加えると、10 期間の終わりの住民が単独の住宅の上限 4 を超える" }
    }
    */
    @Test
    fun residentsExceedSingleHouseCapAfterExpansion() {
        val (_, residents) = runExpansion()
        assertTrue(
            residents.last() > 4,
            "10 期間後の住民が単独の住宅の上限 4 を超えません: 期間ごとの住民 $residents",
        )
    }

    /*
    {
      "責務": { "treasuryNeverNegativeAfterExpansion": "二棟目を加えても、期間の終わりごとの残高が負にならない" }
    }
    */
    @Test
    fun treasuryNeverNegativeAfterExpansion() {
        val (balances, _) = runExpansion()
        // 期間の終わりごとに残高が負でないことを確かめる
        balances.forEachIndexed { index, balance ->
            assertTrue(balance >= 0L, "期間 ${index + 1} の終わりで残高が負になりました: $balance")
        }
    }
}
