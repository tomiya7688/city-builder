package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/*
{
  "責務": { "CityWorldTest": "組み立てた都市で、学校の枠の同期・撤去の在学の検査・製造が一つの組として働くことを確かめる" },
  "処理": ["道路・敷地・建物を置く", "時刻を進めて完成させる", "操作と在学の台帳の結果を確かめる"],
  "補足": ["バランスの値は検査用の仮の値"]
}
*/
final class CityWorldTest {

    /*
    {
      "責務": { "build": "道路と敷地を置いた、検査用の都市を作る" },
      "処理": ["バランスの値を渡して都市を組み立てる", "道路と三つの敷地を置く"],
      "戻り値": { "city": "検査用の都市" }
    }
    */
    private fun build(): CityWorld {
        val city = CityWorld.create(
            clock = SimulationClock(),
            terrain = TerrainGrid(30, 20, emptySet()),
            recipes = listOf(ProductionRecipe(GoodCategory.INDUSTRIAL_MATERIAL, GoodCategory.DAILY_GOODS, 2L)),
            productionSlotUnits = 3L,
            purchaseQuantities = PurchaseQuantities(GoodCategory.entries.associateWith { if (it == GoodCategory.DAILY_GOODS) 1L else 0L }),
            storeSlotUnits = 4L,
            economyPeriodMs = 10L,
            fiscalPeriodMs = 1_000L,
            taxPerResident = 0L,
            businessTaxPerBuilding = 0L,
            buildCost = 0L,
            notificationCapacity = 10,
        )
        city.parts.layout.placeRoad(CellPos(0, 5), CellPos(20, 5))
        city.parts.layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        city.parts.layout.placePlot(PlotId(2L), PlotRect(CellPos(7, 6), 2, 2))
        city.parts.layout.placePlot(PlotId(3L), PlotRect(CellPos(11, 6), 2, 2))
        return city
    }

    /*
    {
      "責務": { "completedSchoolsFeedTheDemolitionGuard": "完成した学校の枠が操作の検査に効き、在学を超える撤去が拒否されることを確かめる" },
      "処理": [
        "定員30と10の学校を置いて完成させる",
        "在学を35人入れる",
        "定員30の学校の撤去が拒否され、建物が稼働のまま残ることを確かめる"
      ],
      "補足": ["撤去後の枠は10で、在学の35を下回る"]
    }
    */
    @Test
    fun completedSchoolsFeedTheDemolitionGuard() {
        val city = build()
        city.parts.zoning.setZone(PlotId(1L), ZoneUse.SCHOOL)
        city.parts.zoning.setZone(PlotId(2L), ZoneUse.SCHOOL)
        city.parts.lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.SCHOOL, 0L, 10L, 30)
        city.parts.lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.SCHOOL, 0L, 10L, 10)
        city.runner.advanceTo(10L)
        for (i in 1L..35L) assertTrue(city.education.enroll(CitizenId(i), 0L, higher = false))
        val result = city.commands.demolishBuilding(BuildingId(1L))
        assertFalse(result.ok)
        assertEquals(BuildingState.OPERATING, city.parts.lifecycle.buildingOf(BuildingId(1L))?.state)
    }

    /*
    {
      "責務": { "industryRunsInTheWiredWorld": "組み立てた都市で、工業の在庫が時刻の進行で製品になることを確かめる" },
      "処理": ["工業に原料十個を置く", "完成させ、期間を一つ締める", "製品三個と原料の残りを確かめる"],
      "補足": ["住民がいないので、製品は店舗へ補充されない"]
    }
    */
    @Test
    fun industryRunsInTheWiredWorld() {
        val city = build()
        city.parts.zoning.setZone(PlotId(3L), ZoneUse.INDUSTRIAL)
        city.parts.lifecycle.start(BuildingId(3L), PlotId(3L), ZoneUse.INDUSTRIAL, 0L, 10L, 0)
        city.inventory.deposit(BuildingId(3L), GoodCategory.INDUSTRIAL_MATERIAL, 10L)
        city.runner.advanceTo(10L)
        city.runner.advanceTo(20L)
        assertEquals(3L, city.inventory.stockAt(BuildingId(3L), GoodCategory.DAILY_GOODS))
        assertEquals(4L, city.inventory.stockAt(BuildingId(3L), GoodCategory.INDUSTRIAL_MATERIAL))
    }
}
