package com.tomiya.citybuilder.process

/*
{
  "責務": { "UtilityLevel": "建物または接続成分に対するインフラ供給状態を表す" },
  "処理": ["十分供給・不足あり・供給なしを区別する"],
  "補足": ["CITY_SERVICES_ENVIRONMENT §1 の Available / Limited / Unavailable に対応"]
}
*/
enum class UtilityLevel {
    AVAILABLE,
    LIMITED,
    UNAVAILABLE,
}
