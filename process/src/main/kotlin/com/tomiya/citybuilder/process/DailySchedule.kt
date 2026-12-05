package com.tomiya.citybuilder.process

/*
{
  "責務": { "DailySchedule": "学校・勤務・買い物の時間帯を、一日の何時から何時までかで持つ（バランスデータ。POPULATION_ECONOMY §2）" },
  "フィールド": {
    "schoolStartHour": "学校の開始の時（0〜23）",
    "schoolEndHour": "学校の終了の時（開始より後、24 以下）",
    "workStartHour": "勤務の開始の時（0〜23）",
    "workEndHour": "勤務の終了の時（開始より後、24 以下）",
    "shopStartHour": "買い物の開始の時（0〜23）",
    "shopEndHour": "買い物の終了の時（開始より後、24 以下）"
  },
  "処理": ["各時間帯の開始と終了が一日の中に収まり、開始が終了より前か確かめる", "時が時間帯に入っているかを返す（終了の時は含まない）"],
  "副作用": {},
  "エラー": { "IllegalArgumentException": "時が範囲外、開始が終了以上" },
  "補足": ["既定値は defaultSchedule() が返す。時間帯は一日の中で完結し、日をまたがない"]
}
*/
final data class DailySchedule(
    val schoolStartHour: Int,
    val schoolEndHour: Int,
    val workStartHour: Int,
    val workEndHour: Int,
    val shopStartHour: Int,
    val shopEndHour: Int,
) {
    init {
        requireWindow("学校", schoolStartHour, schoolEndHour)
        requireWindow("勤務", workStartHour, workEndHour)
        requireWindow("買い物", shopStartHour, shopEndHour)
    }

    /*
    {
      "責務": { "inSchool": "時が学校の時間帯に入っているかを返す" },
      "引数": { "hour": "時（0〜23）" },
      "戻り値": { "inside": "入っているかどうか" }
    }
    */
    fun inSchool(hour: Int): Boolean = hour in schoolStartHour until schoolEndHour

    /*
    {
      "責務": { "inWork": "時が勤務の時間帯に入っているかを返す" },
      "引数": { "hour": "時（0〜23）" },
      "戻り値": { "inside": "入っているかどうか" }
    }
    */
    fun inWork(hour: Int): Boolean = hour in workStartHour until workEndHour

    /*
    {
      "責務": { "inShop": "時が買い物の時間帯に入っているかを返す" },
      "引数": { "hour": "時（0〜23）" },
      "戻り値": { "inside": "入っているかどうか" }
    }
    */
    fun inShop(hour: Int): Boolean = hour in shopStartHour until shopEndHour

    companion object {
        /*
        {
          "責務": { "defaultSchedule": "v1 の既定の時間帯を返す（学校 8〜14 時、勤務 9〜17 時、買い物 18〜20 時）" },
          "戻り値": { "schedule": "既定の時間帯" }
        }
        */
        fun defaultSchedule(): DailySchedule = DailySchedule(
            schoolStartHour = 8,
            schoolEndHour = 14,
            workStartHour = 9,
            workEndHour = 17,
            shopStartHour = 18,
            shopEndHour = 20,
        )

        /*
        {
          "責務": { "requireWindow": "時間帯の開始と終了を検査する" },
          "処理": ["開始と終了が 0〜24 の範囲か確かめる", "開始が終了より前か確かめる"],
          "引数": { "name": "時間帯の名前（エラー文用）", "start": "開始の時", "end": "終了の時" },
          "エラー": { "IllegalArgumentException": "範囲外、開始が終了以上" }
        }
        */
        private fun requireWindow(name: String, start: Int, end: Int) {
            require(start in 0..23) { "${name}の開始は 0〜23 である必要があります: $start" }
            require(end in 1..24) { "${name}の終了は 1〜24 である必要があります: $end" }
            require(start < end) { "${name}の開始は終了より前である必要があります: $start >= $end" }
        }
    }
}
