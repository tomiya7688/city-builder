package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId

/*
{
  "責務": { "ActivityCensus": "住民の在学・勤務の状態と、時刻から、今いる活動の種類ごとの人数を数える（POPULATION_ECONOMY §2 の一日の過ごし方）" },
  "フィールド": {
    "schedule": "学校・勤務・買い物の時間帯（参照のみ）"
  },
  "処理": [
    "住民ごとに、在学中で学校の時間帯なら学校、勤務中で勤務の時間帯なら勤務、買い物の時間帯なら買い物、それ以外は家とする",
    "活動の種類ごとに人数を数える"
  ],
  "副作用": {},
  "補足": ["優先順位は学校、勤務、買い物、家。学校と勤務が同じ時間帯なら学校を優先する", "同じ入力は同じ結果になる"]
}
*/
final class ActivityCensus(private val schedule: DailySchedule) {

    /*
    {
      "責務": { "activityOf": "一人の住民が、時刻に今いる活動を返す" },
      "処理": ["在学と学校の時間帯を確かめる", "勤務と勤務の時間帯を確かめる", "買い物の時間帯を確かめる", "どれでもなければ家"],
      "引数": { "hour": "時（0〜23）", "enrolled": "在学中か", "employed": "勤務中か" },
      "戻り値": { "kind": "活動の種類" },
      "副作用": {}
    }
    */
    fun activityOf(hour: Int, enrolled: Boolean, employed: Boolean): ActivityKind {
        require(hour in 0..23) { "時は 0〜23 である必要があります: $hour" }
        return when {
            enrolled && schedule.inSchool(hour) -> ActivityKind.SCHOOL
            employed && schedule.inWork(hour) -> ActivityKind.WORK
            schedule.inShop(hour) -> ActivityKind.SHOP
            else -> ActivityKind.HOME
        }
    }

    /*
    {
      "責務": { "count": "住民の一覧を、時刻の活動ごとに数える" },
      "処理": ["住民ごとに活動を求め、種類ごとに数える（種類は ActivityKind の順）"],
      "引数": {
        "hour": "時（0〜23）",
        "people": "住民の在学・勤務の状態（個体ID → 在学か、勤務中か）"
      },
      "戻り値": { "counts": "活動の種類 → 人数（全種類を含む）" },
      "エラー": { "IllegalArgumentException": "時が範囲外" }
    }
    */
    fun count(hour: Int, people: Map<EntityId, Pair<Boolean, Boolean>>): Map<ActivityKind, Int> {
        val counts = LinkedHashMap<ActivityKind, Int>()
        ActivityKind.values().forEach { counts[it] = 0 }
        for ((_, status) in people) {
            val kind = activityOf(hour, enrolled = status.first, employed = status.second)
            counts[kind] = (counts[kind] ?: 0) + 1
        }
        return counts
    }
}
