package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/*
{
  "責務": { "HousingCapacityBuildTest": "設定の city.housing.capacity（6）の値が、住宅を建てた時の建物の定員に届くことを確かめる" },
  "補足": [
    "process 層では、建設の定員は呼び出し側が渡す値で決まる（CityCommands.startBuilding の引数）",
    "設定の既定値を操作の省略時に使うのは ui 層（OperationParser / CityCommandText）で、この試験の範囲の外",
    "この試験は、設定から読んだ値（CityBalance.housingCapacity）を建設の引数へ渡せば、建物の定員が同じ値になることを確かめる"
  ]
}
*/
final class HousingCapacityBuildTest {
    /*
    {
      "責務": { "configuredText": "配布の例の設定の city.housing.capacity を 6 に変えた設定の文字を作る" },
      "戻り値": { "text": "定員を 6 にした設定の中身" },
      "補足": ["例の設定には city.housing.capacity=4 の行がある（既定値 4 と同じ行）"]
    }
    */
    private fun configuredText(): String {
        val example = File("../config/city-builder.balance.example").readText(Charsets.UTF_8)
        return example.replace("city.housing.capacity=4", "city.housing.capacity=6")
    }

    /*
    {
      "責務": { "builtHouseHasConfiguredCapacity": "設定の定員 6 で住宅を一つ建て、その建物の定員が 6 になることを確かめる" },
      "処理": [
        "設定を読み、housingCapacity が 6 であることを確かめる",
        "設定の値で都市を組み立て、道路と敷地を置いて住宅用途にする",
        "設定の定員（housingCapacity）を引数にして住宅を建て、建設が通ることを確かめる",
        "建物の定員が 6 で、用途が住宅であることを確かめる"
      ],
      "エラー": { "AssertionError": "建設が拒否された、または定員が 6 でない時" }
    }
    */
    @Test
    fun builtHouseHasConfiguredCapacity() {
        // 設定から都市のバランスを読み、定員が 6 であることを先に確かめる
        val balance = CityBalanceReader.parse(configuredText())
        assertEquals(6, balance.housingCapacity)

        // 設定の値で都市を組み立てる（盤面の大きさ・資金は例の設定のまま）
        val world = balance.newWorld(SimulationClock())
        assertTrue(world.commands.placeRoad(CellPos(0, 0), CellPos(10, 0)).ok)
        assertTrue(world.commands.placePlot(PlotId(1L), PlotRect(CellPos(4, 1), 2, 2)).ok)
        assertTrue(world.commands.zonePlot(PlotId(1L), ZoneUse.RESIDENTIAL).ok)

        // 住宅を建てる。定員には設定から読んだ値を渡す
        val result = world.commands.startBuilding(
            BuildingId(1L),
            PlotId(1L),
            ZoneUse.RESIDENTIAL,
            durationMs = 1_000L,
            capacity = balance.housingCapacity,
        )
        assertTrue(result.ok, "住宅の建設が拒否されました: ${result.reason}")

        // 建物の定員と用途を確かめる（定員が設定と違えば、ここで失敗する）
        val house = world.parts.lifecycle.buildingOf(BuildingId(1L))
        assertEquals(ZoneUse.RESIDENTIAL, house?.use)
        assertEquals(balance.housingCapacity, house?.capacity)
        assertEquals(6, house?.capacity)
    }
}
