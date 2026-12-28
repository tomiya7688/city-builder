package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

// 長い時間の経済検査: 既定の設定（config/city-builder.balance.example）で都市を作り、財政の周期を多数進めても、資金が止まって建設できなくならないことを数値で確かめる（AI を使わない）。
// 操作は CityCommandsTest・CityBoardTest と同じ CityCommands と WorldStepRunner を使う（新しい API は作らない）
/*
{
  "責務": {
    "LongRunEconomyTest": "既定の設定で長い期間を進め、資金が負にならず、最後の周期でも建設が成功することを確かめる"
  },
  "補足": [
    "1 期間 = 60000 ミリ秒、1 歩 = 1000 ミリ秒（SimulationSettings の既定）",
    "進める期間は 30 回（財政の周期を多数）"
  ]
}
*/
final class LongRunEconomyTest {

    /*
    {
      "責務": { "defaultBalance": "既定の設定ファイルから、都市のバランスの値を読む" },
      "処理": ["config/city-builder.balance.example を読む", "CityBalanceReader で値にする"],
      "戻り値": { "balance": "既定の設定の値" },
      "補足": ["テストの作業ディレクトリは process/ なので、設定は ../config から読む（CityBoardTest と同じ）"]
    }
    */
    private fun defaultBalance(): CityBalance {
        val text = File("../config/city-builder.balance.example").readText(Charsets.UTF_8)
        return CityBalanceReader.parse(text)
    }

    /*
    {
      "責務": { "buildOpening": "道路を引き、住宅二棟と商業一棟を建てる（開始の資金で建てられる数）" },
      "処理": [
        "道路を一本引く",
        "住宅の区画を二つ置いて用途を決め、建設を始める",
        "商業の区画を一つ置いて用途を決め、建設を始める（勤務先になり、住民の入居を起こす）"
      ],
      "引数": { "city": "操作の対象の都市" },
      "副作用": { "city": "道路・区画・用途・建設の操作で都市の状態を変える" },
      "補足": ["建設費は建設を始めた時に払うため、開始の資金 1500 で三棟ぶん（残高 0）になる"]
    }
    */
    private fun buildOpening(city: CityWorld) {
        assertTrue(city.commands.placeRoad(CellPos(0, 5), CellPos(20, 5)).ok, "道路を引けません")
        placeAndBuild(city, plot = 1L, rectX = 3, use = ZoneUse.RESIDENTIAL, building = 1L)
        placeAndBuild(city, plot = 2L, rectX = 6, use = ZoneUse.RESIDENTIAL, building = 2L)
        placeAndBuild(city, plot = 3L, rectX = 9, use = ZoneUse.COMMERCIAL, building = 3L)
    }

    /*
    {
      "責務": { "placeAndBuild": "道路に接する敷地を一つ置き、用途を決めて建設を始め、その結果が成功であることを確かめる" },
      "処理": ["敷地を置く（幅 2、高さ 2、道路の一段下）", "用途を決める", "建設を始める（期間 5000 ミリ秒、容量 4）"],
      "引数": {
        "city": "操作の対象の都市",
        "plot": "敷地の番号",
        "rectX": "敷地の左上の横の位置",
        "use": "用途",
        "building": "建物の番号"
      },
      "副作用": { "city": "敷地・用途・建物の状態を変える" },
      "エラー": { "AssertionError": "いずれかの操作が拒否された（理由を含める）" }
    }
    */
    private fun placeAndBuild(city: CityWorld, plot: Long, rectX: Int, use: ZoneUse, building: Long) {
        val placed = city.commands.placePlot(PlotId(plot), PlotRect(CellPos(rectX, 6), 2, 2))
        assertTrue(placed.ok, "区画 $plot を置けません: ${placed.reason}")
        val zoned = city.commands.zonePlot(PlotId(plot), use)
        assertTrue(zoned.ok, "区画 $plot の用途を決められません: ${zoned.reason}")
        val started = city.commands.startBuilding(BuildingId(building), PlotId(plot), use, 5_000L, 4)
        assertTrue(started.ok, "建物 $building を建てられません: ${started.reason}")
    }

    /*
    {
      "責務": { "playPeriods": "期間ごとに止めて、残高と住民の数を記録しながら、指定の期間の数だけ進める" },
      "処理": [
        "期間ごとに、今の時刻から一期間の長さだけ先まで進める",
        "期間の終わりの残高と住民の数を一組ずつ記録する"
      ],
      "引数": {
        "city": "進める都市",
        "periodMs": "一期間の長さ（ミリ秒）",
        "periods": "進める期間の数"
      },
      "戻り値": { "balances": "期間の終わりごとの残高", "residents": "期間の終わりごとの住民の数" }
    }
    */
    private fun playPeriods(city: CityWorld, periodMs: Long, periods: Int): Pair<List<Long>, List<Int>> {
        val balances = mutableListOf<Long>()
        val residents = mutableListOf<Int>()
        repeat(periods) {
            city.runner.advanceTo(city.parts.clock.tick + periodMs)
            balances += city.parts.treasury.balance()
            residents += residentCount(city)
        }
        return balances to residents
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
      "責務": { "fundsStayPositiveAndBuildableAfterThirtyPeriods": "30 期間進めても資金が負にならず、最後の周期で建設が成功し、住民が一人以上いる" },
      "処理": [
        "既定の設定の値で都市を作り、開始の操作を行う",
        "30 期間進め、期間ごとの残高が負でないことを確かめる",
        "最後に住宅を一棟建て、建設が成功することを確かめる（資金が 0 なら失敗する）",
        "最後の残高が 0 でなく、住民が一人以上いることを確かめる"
      ]
    }
    */
    @Test
    fun fundsStayPositiveAndBuildableAfterThirtyPeriods() {
        val balance = defaultBalance()
        val city = balance.newWorld(SimulationClock())
        buildOpening(city)
        val (balances, residents) = playPeriods(city, balance.fiscalPeriodMs, periods = 30)
        balances.forEachIndexed { index, balance ->
            assertTrue(balance >= 0L, "期間 ${index + 1} の終わりで資金が負になりました: $balance（期間ごとの残高 $balances）")
        }
        val finalBalance = balances.last()
        val finalResidents = residents.last()
        assertTrue(finalBalance > 0L, "30 期間後の資金が 0 です（建設できない状態）: 期間ごとの残高 $balances、住民 $residents")
        // 最後の周期で、住宅を一棟建てる（資金があれば成功する）
        val placed = city.commands.placePlot(PlotId(4L), PlotRect(CellPos(12, 6), 2, 2))
        assertTrue(placed.ok, "最後の区画を置けません: ${placed.reason}")
        assertTrue(city.commands.zonePlot(PlotId(4L), ZoneUse.RESIDENTIAL).ok, "最後の区画の用途を決められません")
        val lastBuild = city.commands.startBuilding(BuildingId(4L), PlotId(4L), ZoneUse.RESIDENTIAL, 5_000L, 4)
        assertTrue(lastBuild.ok, "30 期間後に建設できません（残高 $finalBalance）: ${lastBuild.reason}")
        assertTrue(finalResidents >= 1, "30 期間後も住民が一人もいません: 期間ごとの住民 $residents")
    }
}
