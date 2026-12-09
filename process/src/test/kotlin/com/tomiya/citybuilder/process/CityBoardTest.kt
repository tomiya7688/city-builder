package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/*
{
  "責務": { "CityBoardTest": "盤面の写しが、都市の状態を読んだ時点の値を正しく表し、後の操作で変わらないことを確かめる" }
}
*/
final class CityBoardTest {
    /*
    {
      "責務": { "newCity": "配布の例の設定から、空の都市を作る" },
      "戻り値": { "world": "操作前の都市" }
    }
    */
    private fun newCity(): CityWorld {
        val text = File("../config/city-builder.balance.example").readText(Charsets.UTF_8)
        return CityBalanceReader.parse(text).newWorld(SimulationClock())
    }

    @Test
    fun snapshotHasTerrainSizeAndNoContentWhenEmpty() {
        val snapshot = CityBoard.snapshot(newCity())
        assertEquals(64, snapshot.width)
        assertEquals(48, snapshot.height)
        assertTrue(snapshot.plots.isEmpty())
        assertTrue(snapshot.buildings.isEmpty())
    }

    @Test
    fun snapshotShowsPlotAndZoneAndStaysFixedAfterLaterCommands() {
        val world = newCity()
        // 敷地は道路に接して置くため、先に道路を通す
        assertTrue(world.commands.placeRoad(CellPos(0, 0), CellPos(10, 0)).ok)
        assertTrue(world.commands.placePlot(PlotId(1L), PlotRect(CellPos(4, 1), 2, 2)).ok)
        assertTrue(world.commands.zonePlot(PlotId(1L), ZoneUse.RESIDENTIAL).ok)
        val before = CityBoard.snapshot(world)
        assertTrue(before.roads.isNotEmpty())
        val plot = before.plots.single()
        assertEquals(PlotId(1L), plot.id)
        assertEquals(PlotRect(CellPos(4, 1), 2, 2), plot.rect)
        assertEquals(ZoneUse.RESIDENTIAL, plot.zone)

        // 後の操作で用途を変えても、取った写しは変わらない
        assertTrue(world.commands.zonePlot(PlotId(1L), ZoneUse.COMMERCIAL).ok)
        assertEquals(ZoneUse.RESIDENTIAL, before.plots.single().zone)
        assertEquals(ZoneUse.COMMERCIAL, CityBoard.snapshot(world).plots.single().zone)
    }
}
