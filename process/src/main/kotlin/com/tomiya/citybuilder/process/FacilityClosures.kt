package com.tomiya.citybuilder.process

/*
{
  "責務": { "FacilityClosures": "閉鎖中の施設の種類を持つ（学校・職場・店舗のみ閉鎖できる。家は閉鎖しない）" },
  "フィールド": { "closed": "閉鎖中の活動の種類（不変）" },
  "処理": ["閉鎖・再開は新しい値を返す（元の値は変えない）", "閉鎖できるのは学校・勤務・買い物だけ"],
  "副作用": {},
  "エラー": { "IllegalArgumentException": "家を閉鎖しようとした" },
  "補足": ["閉鎖中の施設に向かう住民は、ActivityCensus が家に戻して数える（再計画）"]
}
*/
final class FacilityClosures private constructor(private val closed: Set<ActivityKind>) {

    /*
    {
      "責務": { "isOpen": "施設の種類が営業中（閉鎖されていない）かを返す" },
      "引数": { "kind": "活動の種類" },
      "戻り値": { "open": "閉鎖されていなければ true。家は常に true" },
      "副作用": {}
    }
    */
    fun isOpen(kind: ActivityKind): Boolean = kind !in closed

    /*
    {
      "責務": { "close": "施設を閉鎖した新しい値を返す" },
      "処理": ["閉鎖できる種類か確かめ、閉鎖済みの集合に加える"],
      "引数": { "kind": "閉鎖する活動の種類（学校・勤務・買い物）" },
      "戻り値": { "closures": "閉鎖後の値" },
      "副作用": {},
      "エラー": { "IllegalArgumentException": "家を閉鎖しようとした" }
    }
    */
    fun close(kind: ActivityKind): FacilityClosures {
        require(kind in CLOSABLE) { "閉鎖できるのは学校・勤務・買い物だけです: $kind" }
        return FacilityClosures(closed + kind)
    }

    /*
    {
      "責務": { "reopen": "施設を再開した新しい値を返す" },
      "引数": { "kind": "再開する活動の種類" },
      "戻り値": { "closures": "再開後の値" },
      "副作用": {}
    }
    */
    fun reopen(kind: ActivityKind): FacilityClosures = FacilityClosures(closed - kind)

    companion object {
        // 閉鎖できる活動の種類。家は閉鎖しない
        private val CLOSABLE = setOf(ActivityKind.SCHOOL, ActivityKind.WORK, ActivityKind.SHOP)

        /*
        {
          "責務": { "none": "閉鎖のない状態を返す" },
          "戻り値": { "closures": "全施設が営業中の値" }
        }
        */
        fun none(): FacilityClosures = FacilityClosures(emptySet())

        /*
        {
          "責務": { "of": "閉鎖中の施設の一覧から値を作る" },
          "引数": { "kinds": "閉鎖中の活動の種類" },
          "戻り値": { "closures": "その施設だけが閉鎖中の値" },
          "エラー": { "IllegalArgumentException": "家を含む" }
        }
        */
        fun of(kinds: Set<ActivityKind>): FacilityClosures {
            require(kinds.all { it in CLOSABLE }) { "閉鎖できるのは学校・勤務・買い物だけです: $kinds" }
            return FacilityClosures(kinds)
        }
    }
}
