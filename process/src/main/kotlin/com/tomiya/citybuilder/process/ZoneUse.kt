package com.tomiya.citybuilder.process

/*
{
  "責務": { "ZoneUse": "区画の基本用途（住宅・商業・工業・オフィス）を表す" },
  "処理": ["用途の種類を区別する"],
  "補足": ["WORLD_CONSTRUCTION §5 の4系統。密度や専門化は後の段階で追加する"]
}
*/
enum class ZoneUse {
    RESIDENTIAL,
    COMMERCIAL,
    INDUSTRIAL,
    OFFICE,
}
