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
    "受け入れる住民を順に、空きのある稼働中の住宅に入居させる",
    "同じ住民を、雇用の空きのある稼働中の非住宅に勤務させる"
  ],
  "副作用": { "buildings": "住民が入居する", "employment": "住民の勤務先が決まる" },
  "補足": ["来る人の数は呼び出し側が決める（人口の増加の割合はバランスデータ）", "住宅と雇用が揃わない住民は受け入れない（失業を生まない最小の規則）"]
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
        "受け入れる人を先頭から、空きのある住宅に入居させ、空きのある勤務先を割り当てる"
      ],
      "引数": { "arrivals": "来る住民の一覧（順に受け入れる）", "demand": "住宅の空きと雇用の指標" },
      "戻り値": { "admitted": "受け入れた人数" },
      "副作用": { "buildings": "住民が入居する", "employment": "勤務先が決まる" }
    }
    */
    fun admit(arrivals: List<CitizenId>, demand: DemandReport): Int {
        val count = minOf(demand.housingVacancy(), employment.vacantJobs(), arrivals.size)
        val homes = lifecycle.exportBuildings()
            .filter { it.state == BuildingState.OPERATING && it.use == ZoneUse.RESIDENTIAL }
            .sortedBy { it.id.raw }
        val workplaces = lifecycle.exportBuildings()
            .filter { it.state == BuildingState.OPERATING && it.use != ZoneUse.RESIDENTIAL }
            .sortedBy { it.id.raw }
        for (citizen in arrivals.take(count)) {
            val home = homes.firstOrNull { lifecycle.buildingOf(it.id)?.let { b -> b.residents.size < b.capacity } == true }
            val work = workplaces.firstOrNull { employment.vacantJobsAt(it.id) > 0 }
            // 上の件数の検査で必ず見つかるが、念のため見つからなければ入れない
            if (home == null || work == null) return arrivals.indexOf(citizen)
            lifecycle.assignResident(home.id, citizen)
            employment.assign(citizen, work.id)
        }
        return count
    }
}
