package com.tomiya.citybuilder.process

/*
{
  "責務": { "EducationLedger": "住民の在学と教育の段階を持ち、オフィスの人材の割合（教育を受けた割合）を求める（POPULATION_ECONOMY §2・§3）" },
  "フィールド": {
    "schoolSeats": "学校の在学の枠（バランスデータ。建物の定員の代わりに数で持つ）",
    "enrolled": "在学中の住民",
    "levels": "卒業した住民の教育の段階"
  },
  "処理": [
    "在学は枠が空いている時だけ許す",
    "卒業で在学を外し、段階を記録する",
    "教育を受けた割合（BASIC 以上）を百分率で返す"
  ],
  "副作用": { "enrolled": "在学が増減する", "levels": "卒業で増える" },
  "エラー": { "IllegalArgumentException": "学校の枠が負、住民の総数が負" },
  "補足": [
    "保存は未対応（後続）。在学と段階は同じ時刻の判定の中で決まる",
    "学校の枠を超える在学は拒否するので、在学は枠以下に保たれる"
  ]
}
*/
final class EducationLedger(private val schoolSeats: Long) {
    // 在学中の住民
    private val enrolled = HashSet<CitizenId>()
    // 卒業した住民の段階（在学中は含まない）
    private val levels = HashMap<CitizenId, EducationLevel>()

    init {
        require(schoolSeats >= 0L) { "学校の枠は 0 以上である必要があります: $schoolSeats" }
    }

    /*
    {
      "責務": { "enroll": "住民を在学にする（枠が空いていて、在学でも卒業済みでもない時だけ）" },
      "処理": [
        "在学中・卒業済みでないか確かめる",
        "枠が空いているか確かめる",
        "在学に加える"
      ],
      "引数": { "citizen": "住民ID" },
      "戻り値": { "enrolled": "在学にできたかどうか" },
      "副作用": { "enrolled": "住民を加える" }
    }
    */
    fun enroll(citizen: CitizenId): Boolean {
        if (enrolled.contains(citizen) || levels.containsKey(citizen)) return false
        if (enrolled.size.toLong() >= schoolSeats) return false
        return enrolled.add(citizen)
    }

    /*
    {
      "責務": { "graduate": "在学中の住民を卒業させ、段階を記録する" },
      "処理": [
        "在学中か確かめる",
        "在学から外し、段階を記録する（高等の卒業なら HIGHER、基礎なら BASIC）"
      ],
      "引数": { "citizen": "住民ID", "higher": "高等教育まで終えたか" },
      "戻り値": { "graduated": "卒業させられたかどうか" },
      "副作用": { "enrolled": "住民を外す", "levels": "段階を記録する" }
    }
    */
    fun graduate(citizen: CitizenId, higher: Boolean): Boolean {
        if (!enrolled.remove(citizen)) return false
        levels[citizen] = if (higher) EducationLevel.HIGHER else EducationLevel.BASIC
        return true
    }

    /*
    {
      "責務": { "levelOf": "住民の教育の段階を返す（在学中・未就学は NONE）" },
      "引数": { "citizen": "住民ID" },
      "戻り値": { "level": "教育の段階" }
    }
    */
    fun levelOf(citizen: CitizenId): EducationLevel = levels[citizen] ?: EducationLevel.NONE

    /*
    {
      "責務": { "exportState": "在学中の住民と、卒業した住民の段階を、保存用の写しとして返す" },
      "処理": ["在学中の住民を ID の昇順に並べる", "段階の写しを作る"],
      "戻り値": { "enrolled": "在学中の住民（昇順）", "levels": "卒業した住民の段階" },
      "副作用": { "なし": "読み取りのみ" }
    }
    */
    fun exportState(): Pair<List<CitizenId>, Map<CitizenId, EducationLevel>> =
        Pair(enrolled.sortedBy { it.raw }, HashMap(levels))

    /*
    {
      "責務": { "restoreState": "保存された在学と段階を、空の台帳へ戻す" },
      "処理": [
        "台帳が空か確かめる",
        "在学が学校の枠以下か確かめる",
        "在学と卒業済みが重なっていないか確かめる",
        "段階は未就学（NONE）を含まないか確かめる",
        "在学と段階を戻す"
      ],
      "引数": { "enrolled": "在学中の住民", "levels": "卒業した住民の段階" },
      "副作用": { "enrolled": "戻す", "levels": "戻す" },
      "エラー": { "IllegalArgumentException": "台帳が空でない、枠を超える在学、在学と卒業の重なり、未就学の段階" }
    }
    */
    fun restoreState(enrolledList: List<CitizenId>, levelMap: Map<CitizenId, EducationLevel>) {
        require(enrolled.isEmpty() && levels.isEmpty()) { "教育の台帳が空ではありません" }
        require(enrolledList.size.toLong() <= schoolSeats) { "在学が学校の枠を超えています" }
        require(enrolledList.toSet().size == enrolledList.size) { "在学の住民が重複しています" }
        require(enrolledList.none { levelMap.containsKey(it) }) { "在学と卒業済みが重なっています" }
        require(levelMap.values.none { it == EducationLevel.NONE }) { "卒業の段階に未就学は使えません" }
        enrolled.addAll(enrolledList)
        levels.putAll(levelMap)
    }

    /*
    {
      "責務": { "enrolledCount": "在学中の住民の数を返す" },
      "戻り値": { "count": "在学中の住民の数" }
    }
    */
    fun enrolledCount(): Int = enrolled.size

    /*
    {
      "責務": { "educatedPercent": "総住民のうち、BASIC 以上の割合を百分率で返す（オフィスの教育の割合に使う）" },
      "処理": [
        "総住民が 0 なら 0 を返す",
        "BASIC 以上の人数に 100 を掛けて総住民で割る（切り捨て、100 を超えない）"
      ],
      "引数": { "totalResidents": "都市の住民の総数" },
      "戻り値": { "percent": "教育を受けた割合（0〜100）" },
      "エラー": { "IllegalArgumentException": "住民の総数が負" }
    }
    */
    fun educatedPercent(totalResidents: Long): Int {
        require(totalResidents >= 0L) { "住民の総数は 0 以上である必要があります: $totalResidents" }
        if (totalResidents == 0L) return 0
        val educated = levels.values.count { it != EducationLevel.NONE }.toLong()
        return minOf(100L, educated * 100L / totalResidents).toInt()
    }
}
