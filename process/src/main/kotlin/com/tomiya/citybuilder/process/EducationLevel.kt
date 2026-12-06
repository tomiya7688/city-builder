package com.tomiya.citybuilder.process

/*
{
  "責務": { "EducationLevel": "住民の教育の段階を表す（POPULATION_ECONOMY §2 の就学と教育水準）" },
  "フィールド": {
    "NONE": "未就学（学校に通ったことがない）",
    "BASIC": "基礎教育を終えた",
    "HIGHER": "高等教育を終えた（BASIC を含む）"
  },
  "補足": ["在学中の住民は段階を持たず、EducationLedger が在学として数える"]
}
*/
enum class EducationLevel {
    NONE,
    BASIC,
    HIGHER,
}
