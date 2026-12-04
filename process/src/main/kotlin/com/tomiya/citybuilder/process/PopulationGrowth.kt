package com.tomiya.citybuilder.process

/*
{
  "責務": { "PopulationGrowth": "新しく来る住民を、住宅の空きと雇用の空きの範囲で受け入れ、住宅と勤務先を割り当てる" },
  "フィールド": {
    "lifecycle": "建物の状態（参照のみ、住宅の入居を行う）",
    "employment": "勤務先の割り当て（参照のみ、勤務先を割り当てる）"
  },
  "処理": [
    "住宅の空きと雇用の空きの少ない方を、受け入れられる人数とする",
    "受け入れる人の住宅と勤務先を、先に全員分決める（この段階では何も変えない）",
    "決めた通りに入居させ、勤務先を割り当てる"
  ],
  "副作用": { "buildings": "住民が入居する", "employment": "住民の勤務先が決まる" },
  "補足": [
    "来る人の数は呼び出し側が決める（人口の増加の割合はバランスデータ）",
    "住宅と雇用が揃わない住民は受け入れない（失業を生まない最小の規則）",
    "受け入れ先は稼働中または空室の住宅（DemandReport.housingVacancy と同じ範囲）"
  ]
}
*/
final class PopulationGrowth(
    private val lifecycle: BuildingLifecycle,
    private val employment: EmploymentRegistry,
) {

    /*
    {
      "責務": { "admit": "新しく来る住民を、住宅と雇用の空きの範囲で受け入れる" },
      "処理": [
        "受け入れられる人数を、住宅の空き・雇用の空き・来る人数の最小とする",
        "来る人の重複、既に住んでいる・勤務している人がいないか確かめる",
        "住宅と勤務先を、先頭の人から空きの順に全員分決める",
        "決めた通りに入居させ、勤務先を割り当てる"
      ],
      "引数": { "arrivals": "来る住民の一覧（順に受け入れる）", "demand": "住宅の空きと雇用の指標" },
      "戻り値": { "admitted": "受け入れた人数" },
      "副作用": { "buildings": "住民が入居する", "employment": "勤務先が決まる" },
      "エラー": { "IllegalArgumentException": "来る人の重複、既に住んでいる・勤務している人がいる（何も変えない）" }
    }
    */
    fun admit(arrivals: List<CitizenId>, demand: DemandReport): Int {
        val count = minOf(demand.housingVacancy(), employment.vacantJobs(), arrivals.size)
        val chosen = arrivals.take(count)
        require(chosen.distinct().size == chosen.size) { "同じ住民が二度来ています" }
        require(chosen.none { lifecycle.residenceOf(it) != null || employment.workplaceOf(it) != null }) {
            "既に住んでいるか勤務している住民が来ています"
        }
        // 空きの一覧は、住宅・勤務先とも ID 順に並べて使う（結果を決まったものにする）
        val homes = lifecycle.exportBuildings()
            .filter { (it.state == BuildingState.OPERATING || it.state == BuildingState.VACANT) && it.use == ZoneUse.RESIDENTIAL }
            .sortedBy { it.id.raw }
            .map { it.id to (it.capacity - it.residents.size) }
            .toMutableList()
        val workplaces = lifecycle.exportBuildings()
            .filter { it.state == BuildingState.OPERATING && it.use != ZoneUse.RESIDENTIAL }
            .sortedBy { it.id.raw }
            .map { it.id to employment.vacantJobsAt(it.id) }
            .toMutableList()
        // 全員分の割り当てを先に決める（ここで失敗すれば何も変わっていない）
        val plan = chosen.map { Triple(it, takeSlot(homes), takeSlot(workplaces)) }
        plan.forEach { (citizen, home, work) ->
            lifecycle.assignResident(home, citizen)
            employment.assign(citizen, work)
        }
        return count
    }

    /*
    {
      "責務": { "takeSlot": "空きのある建物を一つ選び、空きを一つ使う" },
      "処理": [
        "空きが1以上の先頭の建物を探す（無ければ件数の計算が合わないので例外）",
        "その建物の空きを一つ減らす"
      ],
      "引数": { "slots": "建物IDと空きの数の一覧（書き換える）" },
      "戻り値": { "building": "選んだ建物ID" },
      "副作用": { "slots": "選んだ建物の空きを一つ減らす" },
      "エラー": { "IllegalArgumentException": "空きが足りない（件数の計算と食い違う）" }
    }
    */
    private fun takeSlot(slots: MutableList<Pair<BuildingId, Int>>): BuildingId {
        val index = slots.indexOfFirst { it.second > 0 }
        require(index >= 0) { "空きの計算が合いません" }
        val (id, left) = slots[index]
        slots[index] = id to left - 1
        return id
    }
}
