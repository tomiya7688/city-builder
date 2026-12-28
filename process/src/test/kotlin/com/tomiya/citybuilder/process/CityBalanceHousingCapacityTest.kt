package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.File

/*
{
  "責務": { "CityBalanceHousingCapacityTest": "住宅の定員（city.housing.capacity）の既定値と、設定ファイルの値の読み取りを確かめる" }
}
*/
final class CityBalanceHousingCapacityTest {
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
      "責務": { "defaultsWhenHousingCapacityKeyIsMissing": "city.housing.capacity の行が無い設定は、既定値 DEFAULT_HOUSING_CAPACITY で読める" },
      "処理": [
        "例の設定から city.housing.capacity の行を除く",
        "読んだ定員が DEFAULT_HOUSING_CAPACITY と一致することを確かめる"
      ]
    }
    */
    @Test
    fun defaultsWhenHousingCapacityKeyIsMissing() {
        val text = exampleText().lines().filterNot { it.startsWith("city.housing.capacity") }.joinToString("\n")
        assertEquals(CityBalanceReader.DEFAULT_HOUSING_CAPACITY, CityBalanceReader.parse(text).housingCapacity)
    }

    /*
    {
      "責務": { "readsConfiguredHousingCapacity": "設定ファイルの city.housing.capacity の値（6）が読まれる" },
      "処理": [
        "例の設定の city.housing.capacity=4 を 6 に置き換える",
        "読んだ定員が 6 であることを確かめる"
      ]
    }
    */
    @Test
    fun readsConfiguredHousingCapacity() {
        val text = exampleText().replace("city.housing.capacity=4", "city.housing.capacity=6")
        assertEquals(6, CityBalanceReader.parse(text).housingCapacity)
    }
}
