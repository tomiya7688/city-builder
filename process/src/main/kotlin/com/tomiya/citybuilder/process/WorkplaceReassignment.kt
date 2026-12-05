package com.tomiya.citybuilder.process

/*
{
  "責務": { "WorkplaceReassignment": "勤務先を失った住民を、稼働中の非住宅の空きへ再配属する（POPULATION_ECONOMY §2 の再計画）" },
  "フィールド": {
    "employment": "勤務先の登録簿（参照のみ。割り当てと解除はここで行う）",
    "lifecycle": "建物の状態（参照のみ）",
    "knownWorkers": "前回の同期時点の住民 → 勤務先（差分の検出に使う）",
    "seekingWork": "勤務先を失い、まだ次の勤務先が見つかっていない住民"
  },
  "処理": [
    "登録簿の現在の勤務者と前回の差を取り、いなくなった住民を求職中にする",
    "求職中の住民を、住民ID順に稼働中の非住宅の空きへ割り当てる（建物ID順の先頭）",
    "同期の結果を報告する"
  ],
  "副作用": { "employment": "求職中の住民を再割り当てする", "knownWorkers": "同期後の勤務先で置き換える" },
  "補足": [
    "登録簿は勤務先が稼働を止めると記録を消すため、失職は差分で検出する",
    "同期の呼び出し順が同じなら結果も同じになる",
    "求職中の住民の保存は後続（保存形式は後の版で追加する）"
  ]
}
*/
final class WorkplaceReassignment(
    private val employment: EmploymentRegistry,
    private val lifecycle: BuildingLifecycle,
) {
    // 前回の同期時点の勤務者（住民 → 勤務先）
    private val knownWorkers = HashMap<CitizenId, BuildingId>()
    // 勤務先を失い、次を探している住民
    private val seekingWork = HashSet<CitizenId>()

    /*
    {
      "責務": { "sync": "登録簿を見て失職を検出し、求職中の住民を再配属して結果を返す" },
      "処理": [
        "現在の勤務者を取る",
        "求職中のうち、今は勤務している住民を外す",
        "前回いた住民で今いない者を、失職として求職中にする",
        "求職中の住民を住民ID順に、稼働中の非住宅の空きへ割り当てる",
        "前回の記録を今の勤務者で置き換える"
      ],
      "戻り値": { "report": "失職した住民、再配属先、まだ求職中の住民" },
      "副作用": { "employment": "再割り当てをする", "knownWorkers": "置き換える", "seekingWork": "更新する" }
    }
    */
    fun sync(): ReassignmentReport {
        val current = employment.exportWorkplaces()
        seekingWork.removeAll { it in current.keys }
        val lost = knownWorkers.keys.filter { it !in current }.sortedBy { it.raw }
        seekingWork.addAll(lost)
        val reassigned = LinkedHashMap<CitizenId, BuildingId>()
        for (citizen in seekingWork.sortedBy { it.raw }.toList()) {
            val target = openWorkplace() ?: continue
            employment.assign(citizen, target)
            reassigned[citizen] = target
            seekingWork.remove(citizen)
        }
        knownWorkers.clear()
        knownWorkers.putAll(employment.exportWorkplaces())
        return ReassignmentReport(
            lost = lost,
            reassigned = reassigned,
            seeking = seekingWork.sortedBy { it.raw },
        )
    }

    /*
    {
      "責務": { "exportState": "前回の同期時点の勤務者と、求職中の住民の写しを返す（保存用）" },
      "処理": ["前回の勤務者の写しと、求職中の住民の集合の写しを返す（元の値は変えない）"],
      "戻り値": { "known": "住民 → 前回の勤務先", "seeking": "求職中の住民" },
      "副作用": {}
    }
    */
    fun exportState(): Pair<Map<CitizenId, BuildingId>, Set<CitizenId>> =
        Pair(knownWorkers.toMap(), seekingWork.toSet())

    /*
    {
      "責務": { "restoreState": "保存された前回の勤務者と求職中の住民を、空の状態へ戻す" },
      "処理": [
        "空であることを確かめる",
        "求職中の住民が前回の勤務者に含まれないことを確かめる",
        "前回の勤務者と求職中の住民を写す"
      ],
      "引数": { "known": "住民 → 前回の勤務先", "seeking": "求職中の住民" },
      "副作用": { "knownWorkers": "写す", "seekingWork": "写す" },
      "エラー": { "IllegalArgumentException": "空でない、求職中の住民が前回の勤務者にもいる" }
    }
    */
    fun restoreState(known: Map<CitizenId, BuildingId>, seeking: Set<CitizenId>) {
        require(knownWorkers.isEmpty() && seekingWork.isEmpty()) { "再配属の状態が空ではありません" }
        require(seeking.none { it in known }) { "求職中の住民が前回の勤務者にもいます" }
        knownWorkers.putAll(known)
        seekingWork.addAll(seeking)
    }

    /*
    {
      "責務": { "openWorkplace": "雇用の空きがある稼働中の非住宅を、建物ID順の先頭から選ぶ" },
      "処理": ["稼働中の非住宅を建物ID順に並べ、空きが 1 以上の最初の建物を返す"],
      "戻り値": { "building": "選んだ建物ID。空きが無ければnull" },
      "副作用": {}
    }
    */
    private fun openWorkplace(): BuildingId? =
        lifecycle.exportBuildings()
            .filter { it.state == BuildingState.OPERATING && it.use != ZoneUse.RESIDENTIAL }
            .sortedBy { it.id.raw }
            .firstOrNull { employment.vacantJobsAt(it.id) > 0 }
            ?.id
}

/*
{
  "責務": { "ReassignmentReport": "一回の同期の結果（失職・再配属・求職中）を運ぶ" },
  "フィールド": {
    "lost": "今回の同期で勤務先を失った住民（ID順）",
    "reassigned": "今回の同期で再配属された住民 → 新しい勤務先",
    "seeking": "まだ勤務先が見つからず求職中の住民（ID順）"
  },
  "補足": ["値は不変。呼び出し側はこれを読むだけでよい"]
}
*/
final class ReassignmentReport(
    val lost: List<CitizenId>,
    val reassigned: Map<CitizenId, BuildingId>,
    val seeking: List<CitizenId>,
)
