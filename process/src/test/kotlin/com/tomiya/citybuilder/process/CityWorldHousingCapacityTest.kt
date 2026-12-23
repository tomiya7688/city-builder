package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.File

/*
{
  "責務": { "CityWorldHousingCapacityTest": "設定の住宅の定員（city.housing.capacity）が、都市の世界（CityWorld）の既定の定員まで渡ることを確かめる" }
}
*/
final class CityWorldHousingCapacityTest {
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
      "責務": { "newWorldCarriesConfiguredHousingCapacity": "city.housing.capacity=6 の設定から組み立てた都市の既定の定員が 6 になる" },
      "処理": [
        "例の設定の city.housing.capacity=4 を 6 に置き換えて CityBalance を作る",
        "newWorld で都市を組み立てる",
        "都市の housingCapacity が 6 であることを確かめる"
      ]
    }
    */
    @Test
    fun newWorldCarriesConfiguredHousingCapacity() {
        val text = exampleText().replace("city.housing.capacity=4", "city.housing.capacity=6")
        val balance = CityBalanceReader.parse(text)
        val world = balance.newWorld(SimulationClock())
        assertEquals(6, world.housingCapacity)
    }
}
