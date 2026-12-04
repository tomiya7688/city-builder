package com.tomiya.citybuilder.process

/*
{
  "責務": { "EmploymentRegistry": "住民の勤務先（稼働中の非住宅の建物）と、雇用の空きを管理する" },
  "フィールド": {
    "lifecycle": "建物の状態（参照のみ。勤務先は稼働中の非住宅に限る）",
    "jobsPerBuilding": "一棟あたりの雇用数（バランスデータから渡す）",
    "workplaceOf": "住民 → 勤務先の建物（非公開）"
  },
  "処理": ["住民に勤務先を割り当てる（雇用の空きがある稼働中の非住宅に限る）", "勤務を辞める", "空きを数える"],
  "副作用": { "workplaceOf": "割り当てと辞職で変わる" },
  "エラー": { "IllegalArgumentException": "勤務先が稼働中の非住宅でない、雇用の空きが無い、既に勤務先がある、勤務していない住民の辞職" },
  "補足": ["通勤の移動そのものは後続（交通の層）", "勤務先の保存は後続"]
}
*/
final class EmploymentRegistry(
    private val lifecycle: BuildingLifecycle,
    private val jobsPerBuilding: Int,
) {
    // 住民 → 勤務先
    private val workplaceOf = HashMap<CitizenId, BuildingId>()
    // 勤務先 → 勤務者の人数（索引。workplaceOf から常に再計算できる値）
    private val filled = HashMap<BuildingId, Int>()

    init {
        // 雇用数は負にならない
        require(jobsPerBuilding >= 0) { "雇用数は 0 以上である必要があります: $jobsPerBuilding" }
    }

    /*
    {
      "責務": { "assign": "住民に勤務先を割り当てる" },
      "処理": [
        "住民が既に勤務していないか確かめる",
        "勤務先が稼働中の非住宅か確かめる",
        "勤務先に雇用の空きがあるか確かめる",
        "割り当てる"
      ],
      "引数": { "citizen": "住民ID", "workplace": "勤務先の建物ID" },
      "副作用": { "workplaceOf": "勤務先を記録する" },
      "エラー": { "IllegalArgumentException": "上の検査のいずれかに失敗する（何も変えない）" }
    }
    */
    fun assign(citizen: CitizenId, workplace: BuildingId) {
        require(citizen !in workplaceOf) { "既に勤務先があります: ${citizen.raw}" }
        val building = lifecycle.buildingOf(workplace) ?: throw IllegalArgumentException("建物がありません: ${workplace.raw}")
        require(building.state == BuildingState.OPERATING && building.use != ZoneUse.RESIDENTIAL) { "勤務先は稼働中の非住宅に限ります" }
        require(filledJobs(workplace) < jobsPerBuilding) { "勤務先に雇用の空きがありません" }
        workplaceOf[citizen] = workplace
        filled[workplace] = (filled[workplace] ?: 0) + 1
    }

    /*
    {
      "責務": { "leave": "住民が勤務を辞める" },
      "処理": ["勤務していることを確かめる", "勤務先の記録を消す"],
      "引数": { "citizen": "住民ID" },
      "副作用": { "workplaceOf": "記録を消す" },
      "エラー": { "IllegalArgumentException": "勤務していない" }
    }
    */
    fun leave(citizen: CitizenId) {
        val workplace = workplaceOf.remove(citizen) ?: throw IllegalArgumentException("勤務していません: ${citizen.raw}")
        decrement(workplace)
    }

    /*
    {
      "責務": { "releaseWorkplace": "撤去される勤務先の勤務者を全員解放する（撤去の前に呼ぶ）" },
      "処理": ["その建物を勤務先にしている住民の記録を消す"],
      "引数": { "building": "勤務先の建物ID" },
      "戻り値": { "released": "解放した人数" },
      "副作用": { "workplaceOf": "その建物への記録を消す" }
    }
    */
    fun releaseWorkplace(building: BuildingId): Int {
        val workers = workplaceOf.filterValues { it == building }.keys
        workers.forEach { workplaceOf.remove(it) }
        filled.remove(building)
        return workers.size
    }

    /*
    {
      "責務": { "workplaceOf": "住民の勤務先を返す" },
      "処理": ["住民から勤務先を引く"],
      "引数": { "citizen": "住民ID" },
      "戻り値": { "workplace": "勤務先。無ければnull" }
    }
    */
    fun workplaceOf(citizen: CitizenId): BuildingId? = workplaceOf[citizen]

    /*
    {
      "責務": { "vacantJobs": "稼働中の非住宅の雇用の空きの合計を返す" },
      "処理": ["稼働中の非住宅ごとに、雇用数から勤務者を引き、合計する"],
      "戻り値": { "vacant": "雇用の空き" }
    }
    */
    fun vacantJobs(): Int = lifecycle.exportBuildings()
        .filter { it.state == BuildingState.OPERATING && it.use != ZoneUse.RESIDENTIAL }
        .sumOf { jobsPerBuilding - filledJobs(it.id) }

    /*
    {
      "責務": { "vacantJobsAt": "一つの建物の雇用の空きを返す（稼働中の非住宅に限る。それ以外は0）" },
      "処理": ["稼働中の非住宅なら、雇用数から勤務者を引く"],
      "引数": { "building": "建物ID" },
      "戻り値": { "vacant": "雇用の空き" }
    }
    */
    fun vacantJobsAt(building: BuildingId): Int {
        val target = lifecycle.buildingOf(building) ?: return 0
        if (target.state != BuildingState.OPERATING || target.use == ZoneUse.RESIDENTIAL) return 0
        return jobsPerBuilding - filledJobs(building)
    }

    /*
    {
      "責務": { "filledJobs": "建物で勤務している住民の数を返す" },
      "処理": ["勤務先の記録から、その建物の人数を数える"],
      "引数": { "building": "建物ID" },
      "戻り値": { "count": "勤務者の数" }
    }
    */
    private fun filledJobs(building: BuildingId): Int = filled[building] ?: 0

    /*
    {
      "責務": { "decrement": "勤務先の勤務者の人数を一人減らす" },
      "処理": ["人数を減らし、0になれば索引から消す"],
      "引数": { "building": "勤務先" },
      "副作用": { "filled": "人数を減らす" }
    }
    */
    private fun decrement(building: BuildingId) {
        val left = (filled[building] ?: 0) - 1
        if (left <= 0) filled.remove(building) else filled[building] = left
    }
}
