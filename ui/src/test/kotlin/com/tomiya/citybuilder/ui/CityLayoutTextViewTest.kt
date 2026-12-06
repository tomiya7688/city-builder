package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.CellPos
import com.tomiya.citybuilder.process.CityLayout
import com.tomiya.citybuilder.process.PlotId
import com.tomiya.citybuilder.process.PlotRect
import com.tomiya.citybuilder.process.TerrainGrid
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// 配置の文字地図が、水・道路・敷地を正しく示すことを確認する
final class CityLayoutTextViewTest {

    // 5x4 のマップ。左上（上段の左）に水域、横一列の道路、その上に敷地Aを置く
    @Test
    fun rendersWaterRoadAndPlot() {
        val layout = CityLayout(TerrainGrid(5, 4, setOf(CellPos(0, 3))))
        layout.placeRoad(CellPos(0, 1), CellPos(4, 1))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(1, 2), 2, 1))
        // 上段が北（y が大きい行）。水は最上段、敷地は道路の一段上、道路は横一列
        val expected = "~....\n.AA..\n#####\n....."
        assertEquals(expected, CityLayoutTextView(layout).render())
    }
}
