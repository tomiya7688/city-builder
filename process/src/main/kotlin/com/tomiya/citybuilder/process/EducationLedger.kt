package com.tomiya.citybuilder.process

/*
{
  "責務": { "EducationLedger": "住民の在学（入った時刻と目標の段階）と卒業の段階を持ち、時刻が来た在学を卒業させ、オフィスの人材の割合（教育を受けた割合）を求める（POPULATION_ECONOMY §2・§3・§4.1）" },
  "フィールド": {
    "schoolSeats": "初めの学校の在学の枠（バランスデータ。以後は seats で変わる）",
  "seats": "今の学校の在学の枠（稼働中の学校の定員の合計。updateSeats で同期する）",
    "enrolled": "在学中の住民 → 在学の記録（非公開）",
    "levels": "卒業した住民の教育の段階（非公開）"
  },
  "処理": [
    "在学は枠が空いている時だけ許す。入った時刻と目標（高等かどうか）を記録する",
    "卒業で在学を外し、段階を記録する",
    "在学の期間（基礎・高等）が過ぎた在学を、時刻の判定で卒業させる",
    "教育を受けた割合（BASIC 以上）を百分率で返す"
  ],
  "副作用": { "enrolled": "在学が増減する", "levels": "卒業で増える" },
  "エラー": { "IllegalArgumentException": "学校の枠が負、住民の総数が負、期間が 1 未満、時刻が負" },
  "補足": [
    "学校の枠を超える在学は拒否するので、在学は枠以下に保たれる",
    "期間の判定は時刻から決まり、同じ入力は同じ結果になる。外側の時間の進行が卒業の判定を呼ぶ"
  ]
}
*/
final class EducationLedger(schoolSeats: Long) {
    // 今の在学の枠（稼働中の学校の定員の合計に同期する）
    private var seats: Long = schoolSeats
    // 在学中の住民 → 入った時刻と目標の段階
    private val enrolled = HashMap<CitizenId, Enrollment>()
    // 卒業した住民の段階（在学中は含まない）
    private val levels = HashMap<CitizenId, EducationLevel>()

    init {
        require(schoolSeats >= 0L) { "学校の枠は 0 以上である必要があります: $schoolSeats" }
    }

    /*
    {
      "責務": { "Enrollment": "在学の記録（入った時刻と、高等まで行くか）を表す" },
      "フィールド": { "sinceMs": "在学に入った時刻（ミリ秒）", "higher": "高等教育まで行くか" }
    }
    */
    private final data class Enrollment(val sinceMs: Long, val higher: Boolean)

    /*
    {
      "責務": { "EnrollmentEntry": "保存や一覧に使う在学の一人分を表す" },
      "フィールド": {
        "citizen": "住民ID",
        "sinceMs": "在学に入った時刻（ミリ秒）",
        "higher": "高等教育まで行くか"
      },
      "副作用": { "なし": "値のみ" }
    }
    */
    final data class EnrollmentEntry(val citizen: CitizenId, val sinceMs: Long, val higher: Boolean)

    /*
    {
      "責務": { "enroll": "住民を在学にする（枠が空いていて、在学でも卒業済みでもない時だけ）" },
      "処理": [
        "在学中・卒業済みでないか確かめる",
        "枠が空いているか確かめる",
        "入った時刻と目標を記録して在学に加える"
      ],
      "引数": { "citizen": "住民ID", "atMs": "在学に入る時刻（ミリ秒）", "higher": "高等教育まで行くか" },
      "戻り値": { "enrolled": "在学にできたかどうか" },
      "副作用": { "enrolled": "住民を加える" },
      "エラー": { "IllegalArgumentException": "時刻が負" }
    }
    */
    fun enroll(citizen: CitizenId, atMs: Long, higher: Boolean): Boolean {
        require(atMs >= 0L) { "時刻は 0 以上である必要があります: $atMs" }
        if (enrolled.containsKey(citizen) || levels.containsKey(citizen)) return false
        if (enrolled.size.toLong() >= seats) return false
        enrolled[citizen] = Enrollment(atMs, higher)
        return true
    }

    /*
    {
      "責務": { "graduate": "在学中の住民を卒業させ、目標の段階を記録する" },
      "処理": ["在学中か確かめる", "在学から外し、目標の段階を記録する（高等なら HIGHER、基礎なら BASIC）"],
      "引数": { "citizen": "住民ID" },
      "戻り値": { "graduated": "卒業させられたかどうか" },
      "副作用": { "enrolled": "住民を外す", "levels": "段階を記録する" }
    }
    */
    fun graduate(citizen: CitizenId): Boolean {
        val record = enrolled.remove(citizen) ?: return false
        levels[citizen] = if (record.higher) EducationLevel.HIGHER else EducationLevel.BASIC
        return true
    }

    /*
    {
      "責務": { "graduateDue": "期間が過ぎた在学を、時刻の判定で卒業させ、卒業した住民を返す" },
      "処理": [
        "期間（基礎・高等）を検査する",
        "在学を住民IDの昇順に調べ、入った時刻と期間から卒業の時刻を求める",
        "卒業の時刻が今に達していれば卒業させる"
      ],
      "引数": {
        "nowMs": "判定の時刻（ミリ秒）",
        "basicMs": "基礎教育の期間（ミリ秒、1 以上）",
        "higherMs": "高等教育の期間（ミリ秒、1 以上）"
      },
      "戻り値": { "graduated": "今回卒業した住民（昇順）" },
      "副作用": { "enrolled": "卒業した住民を外す", "levels": "段階を記録する" },
      "エラー": { "IllegalArgumentException": "期間が 1 未満、時刻が負" },
      "補足": ["同じ入力は同じ結果になる（住民IDの昇順）", "期間の判定は溢れないように差で比べる"]
    }
    */
    fun graduateDue(nowMs: Long, basicMs: Long, higherMs: Long): List<CitizenId> {
        require(nowMs >= 0L) { "時刻は 0 以上である必要があります: $nowMs" }
        require(basicMs >= 1L) { "基礎教育の期間は 1 以上である必要があります: $basicMs" }
        require(higherMs >= 1L) { "高等教育の期間は 1 以上である必要があります: $higherMs" }
        val due = enrolled.entries
            .filter { (_, record) ->
                val duration = if (record.higher) higherMs else basicMs
                record.sinceMs <= nowMs - duration
            }
            .map { it.key }
            .sortedBy { it.raw }
        due.forEach { graduate(it) }
        return due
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
      "責務": { "updateSeats": "学校の枠を今の稼働中の定員の合計に同期する（建物の完成・撤去のあとに呼ぶ）" },
      "処理": ["枠が負なら拒否する", "在学が新しい枠を超えるなら拒否する（何も変えない）", "枠を置き換える"],
      "引数": { "seats": "稼働中の学校の定員の合計" },
      "副作用": { "seats": "枠を置き換える" },
      "エラー": { "IllegalArgumentException": "枠が負、または在学が枠を超える" },
      "補足": ["在学を追い出さない。撤去は在学の検査（CityCommands）で先に止める"]
    }
    */
    fun updateSeats(seats: Long) {
        require(seats >= 0L) { "学校の枠は 0 以上である必要があります: $seats" }
        require(enrolled.size.toLong() <= seats) { "在学が新しい枠を超えます: 在学 ${enrolled.size}、枠 $seats" }
        this.seats = seats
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
      "責務": { "exportState": "在学と、卒業した住民の段階を、保存用の写しとして返す" },
      "処理": ["在学を住民IDの昇順に並べる", "段階の写しを作る"],
      "戻り値": { "enrolled": "在学の記録（昇順）", "levels": "卒業した住民の段階" },
      "副作用": { "なし": "読み取りのみ" }
    }
    */
    fun exportState(): Pair<List<EnrollmentEntry>, Map<CitizenId, EducationLevel>> {
        val entries = enrolled.entries
            .sortedBy { it.key.raw }
            .map { EnrollmentEntry(it.key, it.value.sinceMs, it.value.higher) }
        return Pair(entries, HashMap(levels))
    }

    /*
    {
      "責務": { "restoreState": "保存された在学と段階を、空の台帳へ戻す" },
      "処理": [
        "台帳が空か確かめる",
        "在学が学校の枠以下か確かめる",
        "在学と卒業済みが重なっていないか、住民が重複していないか確かめる",
        "段階は未就学（NONE）を含まないか確かめる",
        "在学と段階を戻す"
      ],
      "引数": { "entries": "在学の記録", "levelMap": "卒業した住民の段階" },
      "副作用": { "enrolled": "戻す", "levels": "戻す" },
      "エラー": { "IllegalArgumentException": "台帳が空でない、枠を超える在学、在学と卒業の重なり、住民の重複、未就学の段階、時刻が負" }
    }
    */
    fun restoreState(entries: List<EnrollmentEntry>, levelMap: Map<CitizenId, EducationLevel>) {
        require(enrolled.isEmpty() && levels.isEmpty()) { "教育の台帳が空ではありません" }
        require(entries.size.toLong() <= seats) { "在学が学校の枠を超えています" }
        require(entries.map { it.citizen }.toSet().size == entries.size) { "在学の住民が重複しています" }
        require(entries.none { levelMap.containsKey(it.citizen) }) { "在学と卒業済みが重なっています" }
        require(levelMap.values.none { it == EducationLevel.NONE }) { "卒業の段階に未就学は使えません" }
        require(entries.all { it.sinceMs >= 0L }) { "在学の時刻は 0 以上である必要があります" }
        entries.forEach { enrolled[it.citizen] = Enrollment(it.sinceMs, it.higher) }
        levels.putAll(levelMap)
    }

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
