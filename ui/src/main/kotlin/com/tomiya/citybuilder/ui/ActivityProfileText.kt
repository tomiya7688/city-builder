package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.ActivityKind

/*
{
  "責務": { "ActivityProfileText": "一日の活動の推移を、時刻ごとの文字の棒グラフとして描く（ゲーム画面の代わりの文字表示）" },
  "処理": ["時刻ごとに、活動の種類ごとの人数を棒の長さにする", "棒の長さは全体の最大人数を基準に、最大幅で縮める"],
  "フィールド": { "barWidth": "棒の最大の幅（文字数、1 以上）" },
  "副作用": {},
  "エラー": { "IllegalArgumentException": "棒の幅が 1 未満、または推移が 24 個でない" }
}
*/
final class ActivityProfileText(private val barWidth: Int) {
    init {
        require(barWidth >= 1) { "棒の幅は 1 以上である必要があります: $barWidth" }
    }

    /*
    {
      "責務": { "render": "推移を 24 行の文字列にする" },
      "処理": [
        "各時刻の行を、時刻・学校・勤務・買い物・家の順に並べる",
        "人数が 1 以上の種類は、少なくとも 1 文字の棒にする"
      ],
      "引数": { "profile": "時刻順の活動ごとの人数（24 個）" },
      "戻り値": { "lines": "24 行の文字列" },
      "副作用": {},
      "エラー": { "IllegalArgumentException": "推移が 24 個でない" }
    }
    */
    fun render(profile: List<Map<ActivityKind, Int>>): List<String> {
        require(profile.size == 24) { "推移は 24 時間分である必要があります: ${profile.size}" }
        val maxCount = profile.maxOf { counts -> counts.values.maxOrNull() ?: 0 }
        return profile.mapIndexed { hour, counts ->
            val cells = ORDER.joinToString("  ") { kind ->
                val count = counts[kind] ?: 0
                "${LABELS.getValue(kind)} ${bar(count, maxCount)}"
            }
            "%02d時 %s".format(hour, cells)
        }
    }

    /*
    {
      "責務": { "bar": "人数を棒の文字列にする" },
      "処理": ["人数が 0 なら空、1 以上なら最大幅に比例した長さ（最低 1）"],
      "引数": { "count": "人数", "maxCount": "全体の最大人数" },
      "戻り値": { "text": "棒の文字列" },
      "副作用": {}
    }
    */
    private fun bar(count: Int, maxCount: Int): String {
        if (count <= 0 || maxCount <= 0) return ""
        val length = maxOf(1, count * barWidth / maxCount)
        return "#".repeat(length).padEnd(barWidth)
    }

    companion object {
        // 表示する順番（学校・勤務・買い物・家）
        private val ORDER = listOf(ActivityKind.SCHOOL, ActivityKind.WORK, ActivityKind.SHOP, ActivityKind.HOME)
        // 表示の名前
        private val LABELS = mapOf(
            ActivityKind.SCHOOL to "学校",
            ActivityKind.WORK to "勤務",
            ActivityKind.SHOP to "買物",
            ActivityKind.HOME to "家",
            )
    }
}
