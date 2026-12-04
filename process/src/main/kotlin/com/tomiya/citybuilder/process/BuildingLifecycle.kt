package com.tomiya.citybuilder.process

/*
{
  "責務": { "BuildingLifecycle": "建物の建設・完成・撤去と住民の入居を、規則に従って状態に反映する" },
  "フィールド": {
    "queue": "完成予定を入れるイベントキュー（参照のみ）",
    "layout": "敷地の配置（存在の確認に使う）",
    "zoning": "敷地の用途（一致の確認に使う）",
    "buildings": "建物ID → 建物（非公開）",
    "everUsed": "一度でも使った建物IDの集合（IDの再利用を防ぐ、非公開）",
    "residence": "住民ID → 住んでいる建物ID（非公開）"
  },
  "処理": [
    "建設を開始し、完成予定をイベントとして予約する",
    "完成のイベントを受けて稼働に切り替える（古い予定は無視）",
    "稼働中の建物を撤去中にし、撤去が終わると消す",
    "住宅に住民を入居させ、退去させる"
  ],
  "副作用": { "queue": "完成予定を追加する", "buildings": "状態を変える", "residence": "入居を変える" },
  "エラー": {
    "IllegalArgumentException": "敷地が無い、用途が不一致、敷地に既に建物がある、ID再利用、不正な状態からの遷移、住民の二重入居"
  },
  "補足": ["建物は敷地全体を使う（v1）", "定員・容量・需要は後の段階"]
}
*/
final class BuildingLifecycle(
    private val queue: EventQueue,
    private val layout: CityLayout,
    private val zoning: ZoningMap,
) {
    // 建物ID → 建物
    private val buildings = HashMap<BuildingId, Building>()
    // 一度でも使われたIDは、撤去後も再利用しない
    private val everUsed = HashSet<BuildingId>()
    // 住民 → 住んでいる建物
    private val residence = HashMap<CitizenId, BuildingId>()

    /*
    {
      "責務": { "start": "敷地の用途に合う建物の建設を始め、完成予定を予約する" },
      "処理": [
        "IDが未使用か調べる",
        "敷地が配置済みか調べる",
        "用途が敷地の指定と一致するか調べる",
        "敷地に稼働・建設中の建物が無いか調べる",
        "完成予定の時刻に完成イベントを予約する"
      ],
      "引数": {
        "id": "建物ID",
        "plot": "敷地ID",
        "use": "建物の用途",
        "nowMs": "建設を始める時刻",
        "durationMs": "建設にかかる時間（1以上）",
        "capacity": "住める人数の上限（住宅は1以上、他は0以上）"
      },
      "副作用": { "buildings": "建設中の建物を追加する", "everUsed": "IDを使用済みにする", "queue": "完成予定を追加する" },
      "エラー": { "IllegalArgumentException": "上の検査のいずれかに失敗する（何も変えない）" }
    }
    */
    fun start(id: BuildingId, plot: PlotId, use: ZoneUse, nowMs: Long, durationMs: Long, capacity: Int) {
        require(id !in everUsed) { "建物IDは再利用できません: ${id.raw}" }
        require(capacity >= 0) { "定員は 0 以上である必要があります: $capacity" }
        require(use != ZoneUse.RESIDENTIAL || capacity >= 1) { "住宅の定員は 1 以上である必要があります" }
        require(layout.hasPlot(plot)) { "敷地がありません: ${plot.raw}" }
        require(zoning.zoneOf(plot) == use) { "用途が敷地の指定と一致しません" }
        require(buildings.values.none { it.plot == plot }) { "その敷地には既に建物があります" }
        require(durationMs >= 1) { "建設時間は 1 以上である必要があります: $durationMs" }
        val endsAt = nowMs + durationMs
        queue.schedule(endsAt, 0, EventPhase.CONDITION, id)
        everUsed.add(id)
        buildings[id] = Building(id, plot, use, BuildingState.UNDER_CONSTRUCTION, endsAt, emptySet(), capacity)
    }

    /*
    {
      "責務": { "handleEvent": "イベントが建物の完成予定なら、建設中の建物を稼働にする" },
      "処理": [
        "イベントの内容が建物IDか調べる",
        "その建物が建設中で、完成予定時刻がイベントの時刻と一致するか調べる",
        "一致すれば稼働に切り替える"
      ],
      "引数": { "event": "取り出したイベント" },
      "戻り値": { "completed": "稼働に切り替えたらtrue。関係ないイベントや古い予定はfalse" },
      "副作用": { "buildings": "建物の状態を稼働にする" }
    }
    */
    fun handleEvent(event: ScheduledEvent): Boolean {
        val id = event.payload as? BuildingId ?: return false
        val building = buildings[id] ?: return false
        // 撤去や別の完成予定で置き換わった古いイベントは無視する
        if (building.state != BuildingState.UNDER_CONSTRUCTION || building.endsAtMs != event.scheduledAtMs) return false
        buildings[id] = building.copy(state = BuildingState.OPERATING)
        return true
    }

    /*
    {
      "責務": { "beginDemolition": "住民のいない稼働中の建物を撤去中にする" },
      "処理": ["稼働中か調べる", "住民がいないか調べる", "撤去中に切り替える"],
      "引数": { "id": "建物ID" },
      "副作用": { "buildings": "状態を撤去中にする" },
      "エラー": { "IllegalArgumentException": "建物が無い、稼働中でない、住民がいる" }
    }
    */
    fun beginDemolition(id: BuildingId) {
        val building = requireBuilding(id)
        require(building.state == BuildingState.OPERATING) { "稼働中の建物だけ撤去できます" }
        require(building.residents.isEmpty()) { "住民がいる建物は先に退去させてください" }
        buildings[id] = building.copy(state = BuildingState.DEMOLISHING)
    }

    /*
    {
      "責務": { "finishDemolition": "撤去中の建物を消す" },
      "処理": ["撤去中か調べる", "建物を一覧から消す"],
      "引数": { "id": "建物ID" },
      "副作用": { "buildings": "建物を削除する" },
      "エラー": { "IllegalArgumentException": "建物が無い、撤去中でない" }
    }
    */
    fun finishDemolition(id: BuildingId) {
        val building = requireBuilding(id)
        require(building.state == BuildingState.DEMOLISHING) { "撤去中の建物だけ消せます" }
        buildings.remove(id)
    }

    /*
    {
      "責務": { "assignResident": "稼働中の住宅に住民を入居させる" },
      "処理": [
        "建物が稼働中の住宅か調べる",
        "住民が他の建物に住んでいないか調べる",
        "住民を入居させる"
      ],
      "引数": { "id": "建物ID", "citizen": "住民ID" },
      "副作用": { "buildings": "住民を加える", "residence": "入居を記録する" },
      "エラー": { "IllegalArgumentException": "建物が稼働中の住宅でない、住民が既に入居している" }
    }
    */
    fun assignResident(id: BuildingId, citizen: CitizenId) {
        val building = requireBuilding(id)
        require(building.state == BuildingState.OPERATING && building.use == ZoneUse.RESIDENTIAL) {
            "稼働中の住宅にだけ入居できます"
        }
        require(citizen !in residence) { "住民は既に別の建物に住んでいます: ${citizen.raw}" }
        require(building.residents.size < building.capacity) { "定員に達しています: ${building.capacity}人" }
        residence[citizen] = id
        buildings[id] = building.copy(residents = building.residents + citizen)
    }

    /*
    {
      "責務": { "removeResident": "住民を退去させる" },
      "処理": ["住民がその建物に住んでいるか調べる", "住民を外す"],
      "引数": { "id": "建物ID", "citizen": "住民ID" },
      "副作用": { "buildings": "住民を外す", "residence": "退去を記録する" },
      "エラー": { "IllegalArgumentException": "建物が無い、またはその住民が住んでいない" }
    }
    */
    fun removeResident(id: BuildingId, citizen: CitizenId) {
        val building = requireBuilding(id)
        require(citizen in building.residents) { "その建物に住んでいません: ${citizen.raw}" }
        residence.remove(citizen)
        buildings[id] = building.copy(residents = building.residents - citizen)
    }

    /*
    {
      "責務": { "buildingOf": "建物の現在の状態を返す" },
      "処理": ["建物IDから引く"],
      "引数": { "id": "建物ID" },
      "戻り値": { "building": "建物。無ければnull" }
    }
    */
    fun buildingOf(id: BuildingId): Building? = buildings[id]

    /*
    {
      "責務": { "countOperating": "稼働中の建物の数を用途ごとに返す（建設中は含めない）" },
      "処理": ["稼働中で用途が一致する建物を数える"],
      "引数": { "use": "用途" },
      "戻り値": { "count": "稼働中の建物数" }
    }
    */
    fun countOperating(use: ZoneUse): Int =
        buildings.values.count { it.state == BuildingState.OPERATING && it.use == use }

    /*
    {
      "責務": { "requireBuilding": "建物が存在することを確かめて返す" },
      "処理": ["建物を引く", "無ければ例外にする"],
      "引数": { "id": "建物ID" },
      "戻り値": { "building": "見つかった建物" },
      "エラー": { "IllegalArgumentException": "建物が無い" }
    }
    */
    private fun requireBuilding(id: BuildingId): Building =
        buildings[id] ?: throw IllegalArgumentException("建物がありません: ${id.raw}")
}
