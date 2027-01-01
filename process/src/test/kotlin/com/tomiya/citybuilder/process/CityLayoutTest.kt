package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 道路と接道可能な敷地の配置（Phase 1 の到達条件: 道路と接道可能な土地が配置できる）を確認する
final class CityLayoutTest {

    // 20x20 のマップ。(10,2)〜(12,2) が水域
    private val terrain = TerrainGrid(20, 20, setOf(CellPos(10, 2), CellPos(11, 2), CellPos(12, 2)))

    // 直線の道路を、両端を含むセル数で置けることを確認する
    @Test
    fun straightRoadCoversBothEnds() {
        val layout = CityLayout(terrain)
        assertEquals(11, layout.placeRoad(CellPos(0, 5), CellPos(10, 5)))
        assertEquals(11, layout.roadCellCount())
        // 逆向きの指定でも同じ道路になる
        assertEquals(11, CityLayout(terrain).placeRoad(CellPos(10, 5), CellPos(0, 5)))
    }

    // 斜めの道路と、マップ外・水域への道路を拒否することを確認する
    @Test
    fun rejectsDiagonalAndInvalidRoads() {
        val layout = CityLayout(terrain)
        assertThrows(IllegalArgumentException::class.java) { layout.placeRoad(CellPos(0, 0), CellPos(3, 3)) }
        assertThrows(IllegalArgumentException::class.java) { layout.placeRoad(CellPos(18, 5), CellPos(25, 5)) }
        // 水域を含む経路は、全体が拒否され、道路は一つも増えない
        assertThrows(IllegalArgumentException::class.java) { layout.placeRoad(CellPos(9, 2), CellPos(13, 2)) }
        assertEquals(0, layout.roadCellCount())
    }

    // 道路に接する敷地は置け、敷地のセルから取り出せることを確認する
    @Test
    fun plotNextToRoadIsAccepted() {
        val layout = CityLayout(terrain)
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        // 敷地(3,6)-(4,7) は道路(3,5)(4,5)に接する
        val rect = PlotRect(CellPos(3, 6), 2, 2)
        assertTrue(layout.hasFrontage(rect))
        layout.placePlot(PlotId(1L), rect)
        assertEquals(PlotId(1L), layout.plotAt(CellPos(4, 7)))
        assertNull(layout.plotAt(CellPos(9, 9)))
    }

    // 道路に接していない土地は理由つきで拒否されることを確認する（接道なし）
    @Test
    fun landlockedPlotIsRejectedWithReason() {
        val layout = CityLayout(terrain)
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        val rect = PlotRect(CellPos(3, 8), 2, 2)
        assertEquals("道路に接していません（接道なし）。区画は道路に接する位置に置いてください", layout.checkPlot(PlotId(1L), rect))
        assertThrows(IllegalArgumentException::class.java) { layout.placePlot(PlotId(1L), rect) }
    }

    // 直交する道路は交差点として置けるが、同じ向きの重なりは拒否されることを確認する
    @Test
    fun perpendicularRoadsFormIntersection() {
        val layout = CityLayout(terrain)
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        // 南北の道路が横切る（5,5 が交差点）
        layout.placeRoad(CellPos(5, 0), CellPos(5, 9))
        assertEquals(setOf(CellPos(5, 5)), layout.intersectionCells())
        // 同じ向きで重なる道路は拒否する
        assertThrows(IllegalArgumentException::class.java) { layout.placeRoad(CellPos(3, 5), CellPos(6, 5)) }
    }

    // 道路と敷地の重なり、敷地同士の重なり、水域との重なりが理由つきで拒否されることを確認する
    @Test
    fun overlapsAreRejectedWithReasons() {
        val layout = CityLayout(terrain)
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        // 敷地の上に道路は置けない
        assertNotNull(layout.roadBlockerFor(CellPos(4, 7), horizontal = true))
        assertEquals("敷地と重なります", layout.roadBlockerFor(CellPos(4, 7), horizontal = true))
        // 道路と重なる敷地は置けない
        assertEquals("道路と重なります", layout.checkPlot(PlotId(2L), PlotRect(CellPos(5, 4), 2, 2)))
        // 他の敷地と重なる敷地は置けない（接道はしている）
        assertEquals("他の敷地と重なります", layout.checkPlot(PlotId(2L), PlotRect(CellPos(4, 6), 2, 2)))
        // 水域の上の敷地は置けない
        assertEquals("水域です", layout.checkPlot(PlotId(3L), PlotRect(CellPos(10, 1), 2, 2)))
        // 同じ敷地IDは二度使えない
        assertEquals("同じ敷地IDが既にあります", layout.checkPlot(PlotId(1L), PlotRect(CellPos(7, 6), 2, 2)))
    }

    // マップの外にはみ出す敷地を拒否することを確認する
    @Test
    fun plotOutsideMapIsRejected() {
        val layout = CityLayout(terrain)
        layout.placeRoad(CellPos(0, 5), CellPos(19, 5))
        assertEquals("マップの外です", layout.checkPlot(PlotId(1L), PlotRect(CellPos(19, 6), 2, 2)))
    }

    // 接道の判定が、敷地の外側の辺だけを見ることを確認する（敷地の内側の道路は関係ない）
    @Test
    fun frontageUsesOnlyOutsideEdges() {
        val layout = CityLayout(terrain)
        layout.placeRoad(CellPos(0, 0), CellPos(0, 9))
        // 道路(0,y)に、敷地(1,4)-(2,5)は左の辺で接する
        assertTrue(layout.hasFrontage(PlotRect(CellPos(1, 4), 2, 2)))
        // 遠い敷地は接道しない
        assertFalse(layout.hasFrontage(PlotRect(CellPos(5, 4), 2, 2)))
    }

    // 道路の撤去は、接道が無くなる敷地があれば何も変えず、区画を撤去した後は通ることを確認する
    @Test
    fun roadRemovalKeepsPlotsConnected() {
        val layout = CityLayout(terrain)
        layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        layout.placeRoad(CellPos(5, 0), CellPos(5, 10))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(1, 6), 2, 2))
        assertThrows(IllegalArgumentException::class.java) { layout.removeRoad(CellPos(0, 5), CellPos(4, 5)) }
        // 道路の無いセルを含む撤去も、何も変えない
        assertThrows(IllegalArgumentException::class.java) { layout.removeRoad(CellPos(8, 5), CellPos(12, 5)) }
        assertEquals(21, layout.roadCellCount())
        // 交差点の横向きだけを撤去すると、縦の道路は残る
        layout.removeRoad(CellPos(5, 5), CellPos(10, 5))
        assertEquals(16, layout.roadCellCount())
        layout.removePlot(PlotId(1L))
        layout.removeRoad(CellPos(0, 5), CellPos(4, 5))
        assertEquals(11, layout.roadCellCount())
        assertNull(layout.plotAt(CellPos(1, 6)))
    }
}
