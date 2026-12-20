package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.io.File

/*
{
  "責務": { "CityBalanceReaderTest": "都市のバランスの設定が読めて、不正な値は起動前に拒否されることを確かめる" }
}
*/
final class CityBalanceReaderTest {
    /*
    {
      "責務": { "exampleText": "配布の例の設定を読む（テストの基準）" },
      "戻り値": { "text": "例の設定の中身" }
    }
    */
    private fun exampleText(): String =
        File("../config/city-builder.balance.example").readText(Charsets.UTF_8)

    /*
    {
      "責務": { "readsExampleAndBuildsWorld": "例の設定を読み、都市を組み立てられる" }
    }
    */
    @Test
    fun readsExampleAndBuildsWorld() {
        val balance = CityBalanceReader.parse(exampleText())
        assertEquals(64, balance.terrainWidth)
        assertEquals(10_000L, balance.economy.periodMs)
        val world = balance.newWorld(SimulationClock())
        assertEquals(0L, world.parts.clock.tick)
    }

    /*
    {
      "責務": { "rejectsMissingCityKey": "都市のキーが一つでも欠けると拒否する" }
    }
    */
    @Test
    fun rejectsMissingCityKey() {
        val text = exampleText().lines().filterNot { it.startsWith("city.build.cost") }.joinToString("\n")
        assertThrows(IllegalArgumentException::class.java) { CityBalanceReader.parse(text) }
    }

    /*
    {
      "責務": { "rejectsUnknownCityKey": "知らない city. のキーは拒否する" }
    }
    */
    @Test
    fun rejectsUnknownCityKey() {
        val text = exampleText() + "\ncity.weather=sunny\n"
        assertThrows(IllegalArgumentException::class.java) { CityBalanceReader.parse(text) }
    }

    /*
    {
      "責務": { "rejectsOutOfRangeTerrain": "地形の一辺が範囲外なら拒否する" }
    }
    */
    @Test
    fun rejectsOutOfRangeTerrain() {
        val text = exampleText().replace("city.terrain.width=64", "city.terrain.width=2")
        assertThrows(IllegalArgumentException::class.java) { CityBalanceReader.parse(text) }
    }

    /*
    {
      "責務": { "housingCapacityReadsConfiguredValue": "住宅の定員の設定値を読み、行がなければ既定の 4 になる" }
    }
    */
    @Test
    fun housingCapacityReadsConfiguredValue() {
        val configured = exampleText().replace("city.housing.capacity=4", "city.housing.capacity=6")
        assertEquals(6, CityBalanceReader.parse(configured).housingCapacity)
        val missing = exampleText().lines().filterNot { it.startsWith("city.housing.capacity") }.joinToString("\n")
        assertEquals(CityBalanceReader.DEFAULT_HOUSING_CAPACITY, CityBalanceReader.parse(missing).housingCapacity)
    }

    /*
    {
      "責務": { "startingFundsDefaultsWhenTheKeyIsMissing": "開始資金の行がない既存の設定でも、既定の開始資金で読める" }
    }
    */
    @Test
    fun startingFundsDefaultsWhenTheKeyIsMissing() {
        val text = exampleText().lines().filterNot { it.startsWith("city.treasury.start") }.joinToString("\n")
        assertEquals(CityBalanceReader.DEFAULT_STARTING_FUNDS, CityBalanceReader.parse(text).startingFunds)
    }
}
