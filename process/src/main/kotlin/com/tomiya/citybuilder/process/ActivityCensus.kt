package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId

/*
{
  "責務": { "ActivityCensus": "住民の在学・勤務の状態と、時刻・通勤時間・施設の閉鎖から、今いる活動の種類ごとの人数を数える（POPULATION_ECONOMY §2）" },
  "フィールド": { "schedule": "学校・勤務・買い物の時間帯（参照のみ）" },
  "処理": [
    "通勤時間の分だけ勤務の時間帯を後ろにずらして、勤務中かを判定する（出勤は通勤時間の前に始まり、帰りは通勤時間の後に終わる）",
    "閉鎖中の施設は選ばず、その住民は家に戻して数える（再計画）",
    "優先順位は学校、勤務、買い物、家"
  ],
  "副作用": {},
  "補足": ["同じ入力は同じ結果になる。通勤時間が勤務の終わりを超える場合は、勤務は成立しない"]
}
*/
final class ActivityCensus(private val schedule: DailySchedule) {

    /*
    {
      "責務": { "activityOf": "一人の住民が、時刻に今いる活動を返す" },
      "処理": [
        "在学中で学校の時間帯かつ学校が営業中なら学校",
        "勤務中で、通勤時間の分ずらした勤務の時間帯かつ職場が営業中なら勤務",
        "買い物の時間帯かつ店舗が営業中なら買い物",
        "どれでもなければ家（閉鎖中の施設への再計画を含む）"
      ],
      "引数": {
        "hour": "時（0〜23）",
        "enrolled": "在学中か",
        "employed": "勤務中か",
        "commuteHours": "通勤時間（時、0〜23）",
        "closures": "閉鎖中の施設"
      },
      "戻り値": { "kind": "活動の種類" },
      "副作用": {},
      "エラー": { "IllegalArgumentException": "時か通勤時間が範囲外" }
    }
    */
    fun activityOf(
        hour: Int,
        enrolled: Boolean,
        employed: Boolean,
        commuteHours: Int,
        closures: FacilityClosures,
    ): ActivityKind {
        require(hour in 0..23) { "時は 0〜23 である必要があります: $hour" }
        require(commuteHours in 0..23) { "通勤時間は 0〜23 である必要があります: $commuteHours" }
        // 通勤の分だけ勤務を後ろにずらす。前日分の時刻は含めない
        val shiftedHour = hour - commuteHours
        return when {
            enrolled && schedule.inSchool(hour) && closures.isOpen(ActivityKind.SCHOOL) -> ActivityKind.SCHOOL
            employed && shiftedHour >= 0 && schedule.inWork(shiftedHour) && closures.isOpen(ActivityKind.WORK) -> ActivityKind.WORK
            schedule.inShop(hour) && closures.isOpen(ActivityKind.SHOP) -> ActivityKind.SHOP
            else -> ActivityKind.HOME
        }
    }

    /*
    {
      "責務": { "count": "住民の一覧を、時刻の活動ごとに数える" },
      "処理": ["住民ごとに活動を求め、種類ごとに数える（種類は ActivityKind の順、0 も含める）"],
      "引数": {
        "hour": "時（0〜23）",
        "people": "住民の在学・勤務の状態（個体ID → 在学か、勤務中か）",
        "commuteHours": "通勤時間（時、0〜23）",
        "closures": "閉鎖中の施設"
      },
      "戻り値": { "counts": "活動の種類 → 人数（全種類を含む）" },
      "副作用": {},
      "エラー": { "IllegalArgumentException": "時か通勤時間が範囲外" }
    }
    */
    fun count(
        hour: Int,
        people: Map<EntityId, Pair<Boolean, Boolean>>,
        commuteHours: Int,
        closures: FacilityClosures,
    ): Map<ActivityKind, Int> {
        val counts = LinkedHashMap<ActivityKind, Int>()
        ActivityKind.values().forEach { counts[it] = 0 }
        for ((_, status) in people) {
            val kind = activityOf(hour, status.first, status.second, commuteHours, closures)
            counts[kind] = (counts[kind] ?: 0) + 1
        }
        return counts
    }
}
