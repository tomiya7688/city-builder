package com.tomiya.citybuilder.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.tomiya.citybuilder.process.BoardBuilding
import com.tomiya.citybuilder.process.BoardPlot
import com.tomiya.citybuilder.process.BuildingState
import com.tomiya.citybuilder.process.CityBoardSnapshot
import com.tomiya.citybuilder.process.PlotId
import com.tomiya.citybuilder.process.ZoneUse

/*
{
  "責務": { "CityBoardRenderer": "都市の盤面を、地面・敷地・道路・建物の順に層で描く" },
  "フィールド": { "shape": "図形を描く箱（create で用意し、dispose で捨てる）" },
  "処理": [
    "地面を一面に描く",
    "敷地を用途の色で塗る（用途が未定なら灰色）",
    "道路を上に描く",
    "建物を、その敷地の中を状態の色で塗る"
  ],
  "副作用": { "GPU": "図形を描画する" },
  "補足": ["都市の状態は変えない。盤面の写しだけを読む"]
}
*/
final class CityBoardRenderer(private val shape: ShapeRenderer) {
    /*
    {
      "責務": { "draw": "盤面の写しを、与えられた配置で描く" },
      "引数": { "board": "盤面の写し", "geometry": "セルの配置" },
      "副作用": { "GPU": "図形を描画する" }
    }
    */
    fun draw(board: CityBoardSnapshot, geometry: BoardGeometry) {
        val plotsById = board.plots.associateBy { it.id }
        shape.begin(ShapeRenderer.ShapeType.Filled)
        drawGround(board, geometry)
        board.plots.forEach { drawPlot(it, geometry) }
        // 奥（用紙の上側）の建物から手前へ描き、手前の箱が奥の建物を隠すようにする
        board.buildings
            .sortedByDescending { plotsById[it.plot]?.rect?.origin?.y ?: 0 }
            .forEach { drawBuilding(it, plotsById[it.plot], geometry) }
        board.roads.forEach { drawCell(it.x, it.y, ROAD, geometry) }
        shape.end()
    }

    /*
    {
      "責務": { "drawGround": "盤面全体を地面の色で塗る" },
      "引数": { "board": "盤面の写し", "geometry": "セルの配置" }
    }
    */
    private fun drawGround(board: CityBoardSnapshot, geometry: BoardGeometry) {
        shape.color = GROUND
        shape.rect(geometry.originX, geometry.originY, geometry.cell * board.width, geometry.cell * board.height)
    }

    /*
    {
      "責務": { "drawPlot": "敷地の全てのセルを、用途の色で塗る" },
      "引数": { "plot": "敷地", "geometry": "セルの配置" }
    }
    */
    private fun drawPlot(plot: BoardPlot, geometry: BoardGeometry) {
        val color = zoneColor(plot.zone)
        for (dx in 0 until plot.rect.width) {
            for (dy in 0 until plot.rect.height) {
                drawCell(plot.rect.origin.x + dx, plot.rect.origin.y + dy, color, geometry)
            }
        }
    }

    /*
    {
      "責務": { "drawBuilding": "建物を、敷地の各マスに 2.5D の箱として描く（敷地が無ければ描かない）" },
      "引数": { "building": "建物", "plot": "建物の敷地（無ければ null）", "geometry": "セルの配置" }
    }
    */
    private fun drawBuilding(building: BoardBuilding, plot: BoardPlot?, geometry: BoardGeometry) {
        if (plot == null) return
        val color = stateColor(building.state)
        val inset = geometry.cell * INSET
        val size = geometry.cell - 2 * inset
        for (dx in 0 until plot.rect.width) {
            for (dy in 0 until plot.rect.height) {
                val left = geometry.cellLeft(plot.rect.origin.x + dx) + inset
                val bottom = geometry.cellBottom(plot.rect.origin.y + dy) + inset
                // 側面を先に暗い色で塗り、その上に明るい上面を重ねる
                val side = BuildingFaces.side(left, bottom, size, geometry.cell)
                val top = BuildingFaces.top(left, bottom, size, geometry.cell)
                shape.color = BuildingFaces.shade(color)
                shape.rect(side.x, side.y, side.width, side.height)
                shape.color = color
                shape.rect(top.x, top.y, top.width, top.height)
            }
        }
    }

    /*
    {
      "責務": { "drawCell": "一つのセルを色で塗る" },
      "引数": { "x": "セルの x", "y": "セルの y", "color": "色", "geometry": "セルの配置" }
    }
    */
    private fun drawCell(x: Int, y: Int, color: Color, geometry: BoardGeometry) {
        shape.color = color
        shape.rect(geometry.cellLeft(x), geometry.cellBottom(y), geometry.cell, geometry.cell)
    }

    // テストから色を確かめられるよう、同じモジュールの中だけに公開する
    internal companion object {
        /*
        {
          "責務": { "toRgb": "色を 0xRRGGBB の整数にする（3D の盤面の色の表に使う）" },
          "引数": { "color": "色（各成分 0〜1）" },
          "戻り値": { "rgb": "0xRRGGBB の整数（成分は四捨五入して 0〜255）" },
          "副作用": "なし"
        }
        */
        internal fun toRgb(color: Color): Int {
            val r = (color.r * 255f + 0.5f).toInt()
            val g = (color.g * 255f + 0.5f).toInt()
            val b = (color.b * 255f + 0.5f).toInt()
            return (r shl 16) or (g shl 8) or b
        }

        /*
        {
          "責務": { "zoneColor": "用途の色を返す（未定は灰色）" },
          "引数": { "zone": "用途（未定は null）" },
          "戻り値": { "color": "色" }
        }
        */
        internal fun zoneColor(zone: ZoneUse?): Color = when (zone) {
            ZoneUse.RESIDENTIAL -> RESIDENTIAL
            ZoneUse.COMMERCIAL -> COMMERCIAL
            ZoneUse.INDUSTRIAL -> INDUSTRIAL
            ZoneUse.OFFICE -> OFFICE
            ZoneUse.SCHOOL -> SCHOOL
            null -> UNZONED
        }

        /*
        {
          "責務": { "stateColor": "建物の状態の色を返す" },
          "引数": { "state": "建物の状態" },
          "戻り値": { "color": "色" }
        }
        */
        internal fun stateColor(state: BuildingState): Color = when (state) {
            BuildingState.OPERATING -> OPERATING
            BuildingState.UNDER_CONSTRUCTION -> CONSTRUCTION
            BuildingState.RENOVATING -> RENOVATING
            BuildingState.DEMOLISHING -> DEMOLISHING
            BuildingState.VACANT -> VACANT
            BuildingState.ABANDONED -> ABANDONED
        }


        // 盤面の色（用途・状態ごとに一つ）
        internal val GROUND = Color(0.10f, 0.12f, 0.10f, 1f)
        val ROAD = Color(0.55f, 0.55f, 0.55f, 1f)
        val UNZONED = Color(0.30f, 0.27f, 0.22f, 1f)
        val RESIDENTIAL = Color(0.30f, 0.55f, 0.30f, 1f)
        val COMMERCIAL = Color(0.30f, 0.45f, 0.75f, 1f)
        val INDUSTRIAL = Color(0.75f, 0.50f, 0.25f, 1f)
        val OFFICE = Color(0.55f, 0.35f, 0.70f, 1f)
        val SCHOOL = Color(0.80f, 0.75f, 0.30f, 1f)
        val OPERATING = Color(0.95f, 0.95f, 0.90f, 1f)
        val CONSTRUCTION = Color(0.95f, 0.85f, 0.20f, 1f)
        val RENOVATING = Color(0.30f, 0.90f, 0.90f, 1f)
        val DEMOLISHING = Color(0.90f, 0.30f, 0.30f, 1f)
        val VACANT = Color(0.50f, 0.50f, 0.50f, 1f)
        val ABANDONED = Color(0.35f, 0.10f, 0.10f, 1f)

        // 建物を敷地の中で縮めて描く割合
        const val INSET = 0.2f
    }
}
