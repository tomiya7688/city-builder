package com.tomiya.citybuilder.process

/*
{
  "責務": { "ZoneUse": "区画の用途（住宅・商業・工業・オフィス・学校）を表す" },
  "処理": ["用途の種類を区別する"],
  "補足": ["WORLD_CONSTRUCTION §5 の4系統に、学校の用途を加えた。学校は末尾に追加し、保存の序数を変えない。密度や専門化は後の段階で追加する"]
}
*/
enum class ZoneUse {
    RESIDENTIAL,
    COMMERCIAL,
    INDUSTRIAL,
    OFFICE,
    SCHOOL,
    ;

    /*
    {
      "責務": { "employsWorkers": "この用途の建物が勤務先になり、税の対象の事業になるかを返す" },
      "処理": ["住宅と学校は勤務先にしない", "商業・工業・オフィスは勤務先にする"],
      "戻り値": { "Boolean": "勤務先（事業）ならtrue" },
      "補足": ["学校は在学の枠として数えるため、勤務者の割り当てと事業税の対象から外す"]
    }
    */
    val employsWorkers: Boolean
        get() = this == COMMERCIAL || this == INDUSTRIAL || this == OFFICE
}
