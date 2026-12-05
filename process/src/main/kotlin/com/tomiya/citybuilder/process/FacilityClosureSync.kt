package com.tomiya.citybuilder.process

/*
{
  "責務": { "FacilityClosureSync": "建物の状態から、施設の種類ごとの閉鎖を求める（用途の稼働中の建物が一つも無ければ閉鎖）" },
  "フィールド": { "lifecycle": "建物の状態（参照のみ）" },
  "処理": ["店舗は商業の稼働中の建物が無ければ閉鎖", "職場は工業とオフィスの稼働中の建物が両方無ければ閉鎖"],
  "副作用": {},
  "補足": [
    "v1 は都市全体の単位で閉鎖を決める。建物ごとの閉鎖は後続（住民の勤務先の建物ごとに判定する形へ広げる）",
    "学校は建物の用途が無いため、ここでは閉鎖しない"
  ]
}
*/
final class FacilityClosureSync(private val lifecycle: BuildingLifecycle) {

    /*
    {
      "責務": { "closures": "現在の建物の状態から、閉鎖中の施設を返す" },
      "処理": ["商業の稼働中の建物が無ければ店舗を閉鎖", "工業とオフィスの稼働中の建物が無ければ職場を閉鎖"],
      "戻り値": { "closures": "閉鎖中の施設（学校は閉鎖しない）" },
      "副作用": {}
    }
    */
    fun closures(): FacilityClosures {
        val closed = HashSet<ActivityKind>()
        if (lifecycle.countOperating(ZoneUse.COMMERCIAL) == 0) closed.add(ActivityKind.SHOP)
        if (lifecycle.countOperating(ZoneUse.INDUSTRIAL) + lifecycle.countOperating(ZoneUse.OFFICE) == 0) {
            closed.add(ActivityKind.WORK)
        }
        return FacilityClosures.of(closed)
    }
}
