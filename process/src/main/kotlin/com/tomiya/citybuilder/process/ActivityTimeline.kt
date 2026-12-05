package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId

/*
{
  "責務": { "ActivityTimeline": "論理時刻に合わせて一日の活動を進め、一日の人数の推移（24 時間分）と、時刻の間に動いた人数を求める（POPULATION_ECONOMY §2 の外側のループ）" },
  "フィールド": {
    "census": "時刻ごとの活動を求める集計（参照のみ）",
    "clock": "論理時刻から一日の時を求める時計（参照のみ）"
  },
  "処理": ["論理時刻から時を求め、集計に渡す", "一日の 24 時間分を時刻順に数える", "二つの時刻の間に活動が変わった住民を数える"],
  "副作用": {},
  "補足": ["同じ入力は同じ結果になる。住民の状態は引数で渡し、ここでは持たない"]
}
*/
final class ActivityTimeline(
    private val census: ActivityCensus,
    private val clock: ClockHours,
) {

    /*
    {
      "責務": { "censusAt": "論理時刻の活動ごとの人数を返す" },
      "処理": ["論理時刻から時を求め、集計で数える"],
      "引数": {
        "nowMs": "論理時刻（ミリ秒、0 以上）",
        "people": "住民の在学・勤務の状態",
        "commuteHours": "通勤時間（時、0〜23）",
        "closures": "閉鎖中の施設"
      },
      "戻り値": { "counts": "活動の種類 → 人数（全種類を含む）" },
      "副作用": {},
      "エラー": { "IllegalArgumentException": "論理時刻が負、または通勤時間が範囲外" }
    }
    */
    fun censusAt(
        nowMs: Long,
        people: Map<EntityId, Pair<Boolean, Boolean>>,
        commuteHours: Int,
        closures: FacilityClosures,
    ): Map<ActivityKind, Int> = census.count(clock.hourOf(nowMs), people, commuteHours, closures)

    /*
    {
      "責務": { "profileOfDay": "一日 24 時間の、時刻ごとの人数の推移を返す" },
      "処理": ["0 時から 23 時まで、時刻ごとに人数を数える"],
      "引数": {
        "people": "住民の在学・勤務の状態",
        "commuteHours": "通勤時間（時、0〜23）",
        "closures": "閉鎖中の施設"
      },
      "戻り値": { "profile": "時刻（0〜23）順の、活動ごとの人数の一覧（要素は 24 個）" },
      "副作用": {},
      "エラー": { "IllegalArgumentException": "通勤時間が範囲外" }
    }
    */
    fun profileOfDay(
        people: Map<EntityId, Pair<Boolean, Boolean>>,
        commuteHours: Int,
        closures: FacilityClosures,
    ): List<Map<ActivityKind, Int>> = (0..23).map { census.count(it, people, commuteHours, closures) }

    /*
    {
      "責務": { "movedBetween": "二つの時刻の間に活動が変わった住民の数を返す" },
      "処理": ["住民ごとに、両方の時刻の活動を求め、違えば数える"],
      "引数": {
        "fromHour": "始まりの時（0〜23）",
        "toHour": "終わりの時（0〜23）",
        "people": "住民の在学・勤務の状態",
        "commuteHours": "通勤時間（時、0〜23）",
        "closures": "閉鎖中の施設"
      },
      "戻り値": { "moved": "活動が変わった住民の数（0 以上）" },
      "副作用": {},
      "エラー": { "IllegalArgumentException": "時か通勤時間が範囲外" }
    }
    */
    fun movedBetween(
        fromHour: Int,
        toHour: Int,
        people: Map<EntityId, Pair<Boolean, Boolean>>,
        commuteHours: Int,
        closures: FacilityClosures,
    ): Int {
        var moved = 0
        for ((_, status) in people) {
            val before = census.activityOf(fromHour, status.first, status.second, commuteHours, closures)
            val after = census.activityOf(toHour, status.first, status.second, commuteHours, closures)
            if (before != after) moved++
        }
        return moved
    }

    companion object {
        /*
        {
          "責務": { "peakHour": "一日の推移で、ある活動の人数が最も多い時刻を返す" },
          "処理": ["時刻順に見て、最大の人数を初めて示した時刻を選ぶ（同点は早い時刻）"],
          "引数": {
            "profile": "時刻順の活動ごとの人数（profileOfDay の結果）",
            "kind": "活動の種類"
          },
          "戻り値": { "hour": "最も多い時刻（0〜23）" },
          "副作用": {},
          "エラー": { "IllegalArgumentException": "推移が 24 個でない" }
        }
        */
        fun peakHour(profile: List<Map<ActivityKind, Int>>, kind: ActivityKind): Int {
            require(profile.size == 24) { "推移は 24 時間分である必要があります: ${profile.size}" }
            var bestHour = 0
            var bestCount = -1
            profile.forEachIndexed { hour, counts ->
                val count = counts[kind] ?: 0
                if (count > bestCount) {
                    bestCount = count
                    bestHour = hour
                }
            }
            return bestHour
        }
    }
}
