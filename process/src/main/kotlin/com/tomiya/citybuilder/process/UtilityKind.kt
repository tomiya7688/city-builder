package com.tomiya.citybuilder.process

/*
{
  "責務": { "UtilityKind": "都市インフラの接続網の種類を区別する" },
  "処理": ["電力・上水・下水を独立したネットワークとして識別する"],
  "補足": ["上水と下水は別系統であり、一方の接続でもう一方を満たさない"]
}
*/
enum class UtilityKind {
    POWER,
    WATER,
    SEWAGE,
}
