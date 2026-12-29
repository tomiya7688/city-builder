package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/*
{
  "責務": { "CityClimateTest": "季節・天候ごとの電力需要および移動時間補正率を検証する" }
}
*/
final class CityClimateTest {
    /*
    {
      "責務": { "calculatesModifiersAcrossSeasonsAndWeather": "季節と天候の組み合わせで補正率が正しく変わることを確かめる" }
    }
    */
    @Test
    fun calculatesModifiersAcrossSeasonsAndWeather() {
        val climate = CityClimate()
        val springClear = climate.snapshot()
        assertEquals(100, springClear.powerDemandPercent)
        assertEquals(100, springClear.travelTimePercent)

        climate.update(Season.WINTER, WeatherKind.SNOW)
        val winterSnow = climate.snapshot()
        assertEquals(125, winterSnow.powerDemandPercent)
        assertEquals(130, winterSnow.travelTimePercent)

        climate.update(Season.SUMMER, WeatherKind.STORM)
        val summerStorm = climate.snapshot()
        assertEquals(135, summerStorm.powerDemandPercent)
        assertEquals(145, summerStorm.travelTimePercent)
    }
}
