package com.tomiya.citybuilder.process

/*
{
  "責務": { "PopulationGrowth": "新しく来る住民を、住宅の空きと雇用の空きの範囲で受け入れ、住宅と勤務先を割り当てる" },
  "フィールド": {
    "lifecycle": "建物の状態（参照のみ、住宅の入居を行う）",
    "employment": "勤務先の割り当て（参照のみ、勤務先を割り当てる）",
    "households": "世帯の登録（入居した住民を一人一世帯として登録する）"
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
    // 既定は空の世帯登録（既存の呼び出しを壊さないため）。都市の組み立てでは都市の世帯登録を渡す
    private val households: HouseholdRegistry = HouseholdRegistry(),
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
        // 全員分の割り当てを先に決める（ここで失敗すれば何も変わっていない）
        val plan = planAssignments(chosen)
        applyPlan(plan)
        return count
    }

    /*
    {
      "責務": { "dismissAll": "建物の住民全員を退去させる（勤務と世帯の登録も外す）" },
      "引数": { "id": "住宅の建物ID" },
      "戻り値": { "count": "退去した人数" },
      "エラー": { "IllegalArgumentException": "建物がない、住民がいない" }
    }
    */
    fun dismissAll(id: BuildingId): Int {
        val building = lifecycle.buildingOf(id) ?: throw IllegalArgumentException("建物がありません: ${id.raw}")
        require(building.residents.isNotEmpty()) { "住民がいません" }
        val leaving = building.residents.sortedBy { it.raw }
        leaving.forEach { dismiss(id, it) }
        return leaving.size
    }

    /*
    {
      "責務": { "dismiss": "住民を住宅から退去させ、勤務を辞めさせ、世帯の登録からも外す" },
      "処理": [
        "住宅から退去させる（失敗すれば何も変えない）",
        "勤務先の割り当てがあれば外す（勤務の無い住民は何もしない）",
        "世帯の登録から外し、空になった世帯を消す"
      ],
      "引数": { "id": "建物ID", "citizen": "住民ID" },
      "副作用": {
        "buildings": "住民が外れる",
        "residence": "退去を記録する",
        "employment": "勤務先の割り当てを外す",
        "households": "住民を外し、空の世帯を消す"
      },
      "エラー": { "IllegalArgumentException": "建物が無い、またはその住民が住んでいない（何も変えない）" },
      "補足": ["住民が退去する時はこの関数を通す（世帯の登録と勤務先の割り当てを残さないため）"]
    }
    */
    fun dismiss(id: BuildingId, citizen: CitizenId) {
        // 住宅から退去させてから勤務と世帯を外す（退去で失敗すれば勤務も世帯も変わらない）
        lifecycle.removeResident(id, citizen)
        // 勤務の記録があれば辞職させる（exportWorkplaces は撤去で無くなった記録を先に消すので、辞職で例外にならない）
        if (employment.exportWorkplaces().containsKey(citizen)) employment.leave(citizen)
        households.removeCitizen(citizen)
    }

    /*
    {
      "責務": { "planAssignments": "受け入れる人それぞれの住宅と勤務先を、空きの順に決める（何も変えない）" },
      "処理": [
        "住宅の空きを、ID順の一覧として集める",
        "勤務先の雇用の空きを、ID順の一覧として集める",
        "先頭の人から順に、空きのある住宅と勤務先を一つずつ選ぶ"
      ],
      "引数": { "chosen": "受け入れる住民（重複・既存の所属は確認済み）" },
      "戻り値": { "plan": "住民・住宅・勤務先の組の一覧" },
      "エラー": { "IllegalArgumentException": "空きの計算が件数と合わない" }
    }
    */
    private fun planAssignments(chosen: List<CitizenId>): List<Triple<CitizenId, BuildingId, BuildingId>> {
        val homes = openHomes()
        val workplaces = openWorkplaces()
        return chosen.map { Triple(it, takeSlot(homes), takeSlot(workplaces)) }
    }

    /*
    {
      "責務": { "openHomes": "住宅の空き（稼働中または空室の住宅）を、ID順の一覧として返す" },
      "処理": ["稼働中または空室の住宅を、ID順に並べて空きの数を付ける"],
      "戻り値": { "slots": "住宅IDと空きの数の一覧" }
    }
    */
    private fun openHomes(): MutableList<Pair<BuildingId, Int>> = lifecycle.exportBuildings()
        .filter { (it.state == BuildingState.OPERATING || it.state == BuildingState.VACANT) && it.use == ZoneUse.RESIDENTIAL }
        .sortedBy { it.id.raw }
        .map { it.id to (it.capacity - it.residents.size) }
        .toMutableList()

    /*
    {
      "責務": { "openWorkplaces": "勤務先の雇用の空き（稼働中の非住宅）を、ID順の一覧として返す" },
      "処理": ["稼働中の非住宅を、ID順に並べて雇用の空きを付ける"],
      "戻り値": { "slots": "勤務先IDと雇用の空きの一覧" }
    }
    */
    private fun openWorkplaces(): MutableList<Pair<BuildingId, Int>> = lifecycle.exportBuildings()
        .filter { it.state == BuildingState.OPERATING && it.use.employsWorkers }
        .sortedBy { it.id.raw }
        .map { it.id to employment.vacantJobsAt(it.id) }
        .toMutableList()

    /*
    {
      "責務": { "applyPlan": "決めた割り当てのとおりに、住民を入居させ、世帯に登録し、勤務先を割り当てる" },
      "処理": ["組ごとに住宅へ入居させ、住民を一人一世帯として登録し、勤務先を割り当てる"],
      "引数": { "plan": "住民・住宅・勤務先の組の一覧" },
      "副作用": { "buildings": "住民が入居する", "households": "住民の世帯を登録する", "employment": "勤務先が決まる" },
      "エラー": { "IllegalArgumentException": "入居・割り当ての検査に失敗する（計画時に検査済みのため通常は起きない）" },
      "補足": ["世帯の番号は住民の番号と同じにする（一人一世帯）", "既に同じ番号の世帯があれば作り直さない"]
    }
    */
    private fun applyPlan(plan: List<Triple<CitizenId, BuildingId, BuildingId>>) {
        plan.forEach { (citizen, home, work) ->
            lifecycle.assignResident(home, citizen)
            // 統計の世帯数は世帯の登録から数えるため、入居した住民を世帯として登録する
            val household = HouseholdId(citizen.raw)
            if (household !in households.exportHouseholds()) households.create(household)
            households.addMember(household, citizen)
            employment.assign(citizen, work)
        }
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
