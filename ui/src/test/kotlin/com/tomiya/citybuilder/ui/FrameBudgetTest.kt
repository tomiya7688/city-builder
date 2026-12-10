package com.tomiya.citybuilder.ui

import com.badlogic.gdx.graphics.Color
import com.tomiya.citybuilder.process.BuildingId
import com.tomiya.citybuilder.process.CellPos
import com.tomiya.citybuilder.process.CityBoard
import com.tomiya.citybuilder.process.CityBoardSnapshot
import com.tomiya.citybuilder.process.CityWorld
import com.tomiya.citybuilder.process.GoodCategory
import com.tomiya.citybuilder.process.PlotId
import com.tomiya.citybuilder.process.PlotRect
import com.tomiya.citybuilder.process.ProductionRecipe
import com.tomiya.citybuilder.process.PurchaseQuantities
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.process.TerrainGrid
import com.tomiya.citybuilder.process.ZoneUse
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 1 フレームの CPU 仕事（GPU を除く）が 60 fps の予算（16 ms）に収まるかを、盤面の幾何計算で確かめる。
// GL の描画（CityBoardRenderer.draw の shape.rect）は含めない。描画の順と幾何の計算だけを同じ関数で通す。
/*
{
  "責務": {
    "FrameBudgetTest": "満員に近い盤面（64x48、建物 200 棟）で、1 フレームの幾何計算の中央値が 16 ms 未満かを確かめる（AI と GPU を使わない）"
  },
  "処理": [
    "都市を組み立て、道路・敷地・建物を置いて稼働させる",
    "1 フレーム分の幾何計算を 60 回行い、最初の 10 回を暖機として捨てる",
    "残りの中央値と最大値を表示し、中央値が 16 ms 未満かを確かめる"
  ],
  "補足": ["予算の値を緩めて通さない。超えたら本体の処理を直す"]
}
*/
final class FrameBudgetTest {

    // 1 フレームの予算（ミリ秒）。60 fps の 1 フレーム
    private val budgetMs = 16.0

    // 計測の回数と、暖機として捨てる回数
    private val runs = 60
    private val warmUp = 10

    // 盤面を描く領域の大きさ（画面の幅と高さから、文字の帯と統計パネルを除いた値に近い仮の値）
    private val areaWidth = 960f
    private val areaHeight = 520f
    private val bottomReserved = 80f

    /*
    {
      "責務": { "buildFullCity": "64x48 の都市に道路を 8 本引き、敷地を並べ、建物を 200 棟稼働させる" },
      "処理": [
        "y = 3, 9, ..., 45 の横道路を、端から端まで引く",
        "各道路の上下に 2x2 の敷地を x を 2 ずつずらして並べる",
        "先頭から 200 枚の敷地を用途ごとに交互に区画し、建物を建てる（所要 1 ms）",
        "数歩進めて、建物を稼働させる"
      ],
      "戻り値": { "city": "稼働中の建物が 200 棟ある都市" },
      "エラー": { "IllegalStateException": "道路・敷地・建物のどれかが置けなかった（検査の結果を理由に含む）" }
    }
    */
    private fun buildFullCity(): CityWorld {
        val city = CityWorld.create(
            clock = SimulationClock(),
            terrain = TerrainGrid(64, 48, emptySet()),
            recipes = listOf(ProductionRecipe(GoodCategory.INDUSTRIAL_MATERIAL, GoodCategory.DAILY_GOODS, 2L)),
            productionSlotUnits = 3L,
            purchaseQuantities = PurchaseQuantities(GoodCategory.entries.associateWith { 1L }),
            storeSlotUnits = 4L,
            economyPeriodMs = 1_000L,
            fiscalPeriodMs = 1_000L,
            taxPerResident = 5L,
            businessTaxPerBuilding = 20L,
            buildCost = 0L,
            notificationCapacity = 10,
            startingFunds = 1_000_000L,
        )
        // 建設費を 0 にし、資金の検査で止まらないようにする（この検査は幾何の計算量を測るため）
        val commands = city.commands
        for (y in 3 until 48 step 6) {
            check(commands.placeRoad(CellPos(0, y), CellPos(63, y)).ok) { "道路を置けません: y=$y" }
        }
        // 道路の上下に 2x2 の敷地を並べる。上の帯は道路の上、下の帯は道路の下に接する
        val plotRects = mutableListOf<PlotRect>()
        for (y in 3 until 48 step 6) {
            for (x in 0 until 64 step 2) {
                plotRects += PlotRect(CellPos(x, y + 1), 2, 2)
                plotRects += PlotRect(CellPos(x, y - 2), 2, 2)
            }
        }
        // 先頭から必要な枚数だけ、敷地を置き、用途を決め、建物を建てる
        var plotId = 0L
        var placed = 0
        for (rect in plotRects) {
            if (placed >= BUILDINGS) break
            plotId += 1L
            val id = PlotId(plotId)
            check(commands.placePlot(id, rect).ok) { "敷地を置けません: ${plotId}" }
            // 用途は住宅と商業を交互にする（建物の状態の色と用途の両方を通すため）
            val use = if (plotId % 2L == 0L) ZoneUse.COMMERCIAL else ZoneUse.RESIDENTIAL
            check(commands.zonePlot(id, use).ok) { "用途を決められません: ${plotId}" }
            check(commands.startBuilding(BuildingId(plotId), id, use, durationMs = 1L, capacity = 4).ok) {
                "建物を建て始められません: ${plotId}"
            }
            placed += 1
        }
        check(placed == BUILDINGS) { "建物を $BUILDINGS 棟置けませんでした（置けたのは $placed 棟）" }
        // 建設の完了を待つ（所要 1 ms のため、数歩で稼働する）
        OperationRunner(city).advanceSteps(2)
        return city
    }

    /*
    {
      "責務": { "frameGeometryWork": "1 フレーム分の盤面の幾何計算を行い、描く矩形の一覧を作る（GPU は使わない）" },
      "処理": [
        "盤面の写しを作る（CityBoard.snapshot。毎フレームの取得と同じ）",
        "格子を領域に収める（BoardFit.fit）",
        "敷地のセルを矩形にする（CityBoardRenderer.draw の drawPlot と同じ幾何）",
        "建物を奥から手前へ並べ、側面と上面の矩形と側面の色を求める（BuildingFaces の側面・上面・暗色）",
        "道路のセルを矩形にする"
      ],
      "引数": { "world": "描く都市" },
      "戻り値": { "drawList": "描く矩形と色の一覧（件数の確認にも使う）" },
      "副作用": { "なし": "都市の状態は変えない。GL は呼ばない" },
      "補足": [
        "色は CityBoardRenderer の companion の値を使う（建物の状態の色は、稼働中の色だけを使う）",
        "CityBoardRenderer.draw の ShapeRenderer 呼び出しは含めない（GL が無いと動かないため）"
      ]
    }
    */
    private fun frameGeometryWork(world: CityWorld): List<Pair<FaceRect, Color>> {
        val snapshot: CityBoardSnapshot = CityBoard.snapshot(world)
        val geometry = BoardFit.fit(snapshot.width, snapshot.height, 0f, bottomReserved, areaWidth, areaHeight)
        val drawList = ArrayList<Pair<FaceRect, Color>>(snapshot.plots.size * 4 + snapshot.buildings.size * 2)
        val plotsById = snapshot.plots.associateBy { it.id }
        // 敷地の各セルを、用途の色で塗る矩形にする（用途の色は検査の対象外なので、灰色の一色で代える）
        for (plot in snapshot.plots) {
            for (cell in plot.rect.cells()) {
                drawList += FaceRect(geometry.cellLeft(cell.x), geometry.cellBottom(cell.y), geometry.cell, geometry.cell) to
                    CityBoardRenderer.UNZONED
            }
        }
        // 奥（用紙の上側）の建物から手前へ並べる（CityBoardRenderer.draw と同じ順）
        val inset = geometry.cell * CityBoardRenderer.INSET
        val size = geometry.cell - 2 * inset
        for (building in snapshot.buildings.sortedByDescending { plotsById[it.plot]?.rect?.origin?.y ?: 0 }) {
            val plot = plotsById[building.plot] ?: continue
            for (cell in plot.rect.cells()) {
                val left = geometry.cellLeft(cell.x) + inset
                val bottom = geometry.cellBottom(cell.y) + inset
                drawList += BuildingFaces.side(left, bottom, size, geometry.cell) to BuildingFaces.shade(CityBoardRenderer.OPERATING)
                drawList += BuildingFaces.top(left, bottom, size, geometry.cell) to CityBoardRenderer.OPERATING
            }
        }
        for (road in snapshot.roads) {
            drawList += FaceRect(geometry.cellLeft(road.x), geometry.cellBottom(road.y), geometry.cell, geometry.cell) to
                CityBoardRenderer.ROAD
        }
        return drawList
    }

    /*
    {
      "責務": { "median": "値の並びの中央値を返す（偶数個のときは中央の二つの平均）" },
      "引数": { "values": "値の並び（1 件以上）" },
      "戻り値": { "median": "中央値" },
      "エラー": { "IllegalArgumentException": "値が空の時" }
    }
    */
    private fun median(values: List<Double>): Double {
        require(values.isNotEmpty()) { "中央値の値が空です" }
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    /*
    {
      "責務": { "fullBoardFrameFitsBudget": "満員に近い盤面で、1 フレームの幾何計算の中央値が 16 ms 未満である" },
      "処理": [
        "都市を組み立て、幾何計算を 60 回行って時間を測る",
        "最初の 10 回を捨て、残りの中央値と最大値を表示する",
        "中央値が 16 ms 未満かを確かめる"
      ],
      "副作用": { "標準出力": "中央値と最大値を表示する" },
      "エラー": { "AssertionError": "中央値が 16 ms 以上の時" }
    }
    */
    @Test
    fun fullBoardFrameFitsBudget() {
        val city = buildFullCity()
        val timesMs = ArrayList<Double>(runs)
        var checksum = 0
        repeat(runs) {
            val start = System.nanoTime()
            val drawList = frameGeometryWork(city)
            val elapsedMs = (System.nanoTime() - start) / 1_000_000.0
            // 結果を使い、計算を最適化で消されないようにする
            checksum += drawList.size
            timesMs += elapsedMs
        }
        val measured = timesMs.drop(warmUp)
        val medianMs = median(measured)
        val maxMs = measured.max()
        System.out.println(
            "FrameBudgetTest: 幾何計算 1 フレーム（建物 $BUILDINGS 棟、計測 ${measured.size} 回）の中央値 " +
                "%.3f ms、最大 %.3f ms（予算 %.1f ms、描く矩形 %d 件）".format(medianMs, maxMs, budgetMs, checksum / runs),
        )
        assertTrue(checksum > 0, "描く矩形が一つも作られていません")
        assertEquals(BUILDINGS, city.parts.lifecycle.countOperating(ZoneUse.RESIDENTIAL) + city.parts.lifecycle.countOperating(ZoneUse.COMMERCIAL))
        assertTrue(
            medianMs < budgetMs,
            "1 フレームの幾何計算の中央値 %.3f ms が予算 %.1f ms を超えました".format(medianMs, budgetMs),
        )
    }

    /*
    {
      "責務": { "companion": "盤面に置く建物の数を、テスト全体で一つの値として持つ" },
      "フィールド": { "BUILDINGS": "盤面に置く建物の数（200 棟）" }
    }
    */
    private companion object {
        const val BUILDINGS = 200
    }
}
