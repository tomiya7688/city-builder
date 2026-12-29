package com.tomiya.citybuilder.process

/*
{
  "責務": { "Season": "季節を表す（CITY_SERVICES_ENVIRONMENT §10）" }
}
*/
enum class Season {
    SPRING,
    SUMMER,
    AUTUMN,
    WINTER,
}

/*
{
  "責務": { "WeatherKind": "天候の種類を表す" }
}
*/
enum class WeatherKind {
    CLEAR,
    RAIN,
    SNOW,
    STORM,
}

/*
{
  "責務": { "ClimateSnapshot": "現在の季節・天候・需要/移動の補正係数を保持する（#52 基盤）" },
  "フィールド": {
    "season": "季節",
    "weather": "天候",
    "powerDemandPercent": "電力需要の百分率補正（100 が基準）",
    "travelTimePercent": "移動所要時間の百分率補正（100 が基準）"
  }
}
*/
final data class ClimateSnapshot(
    val season: Season,
    val weather: WeatherKind,
    val powerDemandPercent: Int,
    val travelTimePercent: Int,
)

/*
{
  "責務": { "CityClimate": "季節と天候を管理し、電力需要と交通所要時間の補正率を算出する" }
}
*/
final class CityClimate(
    private var season: Season = Season.SPRING,
    private var weather: WeatherKind = WeatherKind.CLEAR,
) {
    /*
    {
      "責務": { "update": "季節と天候を更新する" }
    }
    */
    fun update(newSeason: Season, newWeather: WeatherKind) {
        season = newSeason
        weather = newWeather
    }

    /*
    {
      "責務": { "snapshot": "現在の季節・天候に基づく補正係数のスナップショットを返す" },
      "戻り値": { "ClimateSnapshot": "補正係数付きの状態" }
    }
    */
    fun snapshot(): ClimateSnapshot {
        val powerPct = powerDemandPercent(season, weather)
        val travelPct = travelTimePercent(weather)
        return ClimateSnapshot(season, weather, powerPct, travelPct)
    }

    /*
    {
      "責務": { "powerDemandPercent": "季節・天候から電力需要補正（%）を求める" }
    }
    */
    private fun powerDemandPercent(currentSeason: Season, currentWeather: WeatherKind): Int {
        val seasonBase = when (currentSeason) {
            Season.SPRING, Season.AUTUMN -> 100
            Season.SUMMER -> 120
            Season.WINTER -> 125
        }
        return if (currentWeather == WeatherKind.STORM) seasonBase + 15 else seasonBase
    }

    /*
    {
      "責務": { "travelTimePercent": "天候から移動時間補正（%）を求める" }
    }
    */
    private fun travelTimePercent(currentWeather: WeatherKind): Int = when (currentWeather) {
        WeatherKind.CLEAR -> 100
        WeatherKind.RAIN -> 115
        WeatherKind.SNOW -> 130
        WeatherKind.STORM -> 145
    }
}
