package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/*
{
  "責務": { "CityWorldRestoreTest": "保存から復元した都市で、在学・在庫・学校の枠・撤去の検査が保存時と同じに働くことを確かめる" },
  "処理": ["学校と在庫のある都市を作り、保存する", "保存から復元し、在学と在庫と枠を確かめる", "復元後の撤去の検査を確かめる"],
  "補足": ["バランスの値は検査用の仮の値"]
}
*/
final class CityWorldRestoreTest {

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
        return city
    }

    /*
    {
      "責務": { "restoreKeepsEnrollmentSeatsAndStock": "復元した都市で、在学の人数と枠と在庫が保存時と同じになることを確かめる" },
      "処理": [
        "定員30と10の学校を完成させ、在学を35人入れ、在庫を置く",
        "保存して復元する",
        "在学の人数と在庫を確かめ、枠の40を超える五人目以降の入学が枠の範囲で止まることを確かめる"
      ],
      "補足": ["枠は保存された値ではなく、復元した稼働中の学校（40）から決まる"]
    }
    */
    @Test
    fun restoreKeepsEnrollmentSeatsAndStock() {
        val city = build()
        city.parts.zoning.setZone(PlotId(1L), ZoneUse.SCHOOL)
        city.parts.zoning.setZone(PlotId(2L), ZoneUse.SCHOOL)
        city.parts.lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.SCHOOL, 0L, 10L, 30)
        city.parts.lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.SCHOOL, 0L, 10L, 10)
        city.runner.advanceTo(10L)
        for (i in 1L..35L) assertTrue(city.education.enroll(CitizenId(i), 0L, higher = false))
        city.inventory.deposit(BuildingId(1L), GoodCategory.DAILY_GOODS, 2L)

        val snapshot = WorldSnapshotter().capture(city.parts, inventory = city.inventory, education = city.education)
        val restored = CityWorld.restore(
            snapshot = snapshot,
            graph = city.parts.graph,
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
            population = PopulationRules(),
        )

        assertEquals(35, restored.education.enrolledCount())
        assertEquals(2L, restored.inventory.stockAt(BuildingId(1L), GoodCategory.DAILY_GOODS))
        var admitted = 0
        for (i in 100L..200L) {
            if (!restored.education.enroll(CitizenId(i), 0L, higher = false)) break
            admitted++
        }
        assertEquals(5, admitted)
    }

    /*
    {
      "責務": { "restoredDemolitionGuardStillRefuses": "復元した都市でも、在学を超える学校の撤去が拒否されることを確かめる" },
      "処理": ["学校と在学を作って保存する", "復元して定員30の学校の撤去を試みる", "拒否され、建物が稼働のまま残ることを確かめる"],
      "補足": ["復元の後も操作の検査が在学の台帳を見ている"]
    }
    */
    @Test
    fun restoredDemolitionGuardStillRefuses() {
        val city = build()
        city.parts.zoning.setZone(PlotId(1L), ZoneUse.SCHOOL)
        city.parts.zoning.setZone(PlotId(2L), ZoneUse.SCHOOL)
        city.parts.lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.SCHOOL, 0L, 10L, 30)
        city.parts.lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.SCHOOL, 0L, 10L, 10)
        city.runner.advanceTo(10L)
        for (i in 1L..35L) assertTrue(city.education.enroll(CitizenId(i), 0L, higher = false))

        val snapshot = WorldSnapshotter().capture(city.parts, inventory = city.inventory, education = city.education)
        val restored = CityWorld.restore(
            snapshot = snapshot,
            graph = city.parts.graph,
            recipes = emptyList(),
            productionSlotUnits = 3L,
            purchaseQuantities = PurchaseQuantities(GoodCategory.entries.associateWith { 0L }),
            storeSlotUnits = 4L,
            economyPeriodMs = 10L,
            fiscalPeriodMs = 1_000L,
            taxPerResident = 0L,
            businessTaxPerBuilding = 0L,
            buildCost = 0L,
            notificationCapacity = 10,
            population = PopulationRules(),
        )

        val result = restored.commands.demolishBuilding(BuildingId(1L))
        assertFalse(result.ok)
        assertEquals(BuildingState.OPERATING, restored.parts.lifecycle.buildingOf(BuildingId(1L))?.state)
    }
}
