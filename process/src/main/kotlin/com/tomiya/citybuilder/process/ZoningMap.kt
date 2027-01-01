package com.tomiya.citybuilder.process

/*
{
  "責務": { "ZoningMap": "敷地ごとの用途を保持する（区画の指定だけを担う）" },
  "フィールド": { "uses": "敷地ID → 用途（非公開）" },
  "処理": ["敷地に用途を指定する", "敷地の用途を返す"],
  "副作用": { "uses": "指定で敷地の用途を置き換える" },
  "補足": ["用途の指定は建物を完成させない（建物はBuildingLifecycleが扱う）", "敷地が実在するかはCityLayoutが確かめる"]
}
*/
final class ZoningMap {
    // 敷地 → 用途
    private val uses = HashMap<PlotId, ZoneUse>()

    /*
    {
      "責務": { "setZone": "敷地の用途を指定する" },
      "処理": ["敷地の用途を置き換える"],
      "引数": { "plot": "敷地ID", "use": "指定する用途" },
      "副作用": { "uses": "敷地の用途を置き換える" }
    }
    */
    fun setZone(plot: PlotId, use: ZoneUse) {
        uses[plot] = use
    }

    /*
    {
      "責務": { "clearZone": "敷地の用途の指定を消す（敷地の撤去で使う）" },
      "引数": { "plot": "敷地ID" },
      "副作用": { "uses": "敷地の用途を外す" }
    }
    */
    fun clearZone(plot: PlotId) {
        uses.remove(plot)
    }
    /*
    {
      "責務": { "zoneOf": "敷地の用途を返す（未指定ならnull）" },
      "処理": ["敷地IDから用途を引く"],
      "引数": { "plot": "敷地ID" },
      "戻り値": { "use": "用途。未指定ならnull" }
    }
    */
    fun zoneOf(plot: PlotId): ZoneUse? = uses[plot]

    /*
    {
      "責務": { "exportZones": "敷地と用途の写しを返す（保存用）" },
      "処理": ["用途の表を複製して返す"],
      "戻り値": { "zones": "敷地ID → 用途" }
    }
    */
    fun exportZones(): Map<PlotId, ZoneUse> = uses.toMap()
}
