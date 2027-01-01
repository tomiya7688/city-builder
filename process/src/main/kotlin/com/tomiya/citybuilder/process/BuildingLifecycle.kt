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
    private val clock: SimulationClock,
    private val abandonAfterMs: Long,
) {
    init {
        // 放棄までの時間は1以上（空室になってすぐ放棄されないように）
        require(abandonAfterMs >= 1) { "放棄までの時間は 1 以上である必要があります: $abandonAfterMs" }
    }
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
      "エラー": { "IllegalArgumentException": "上の検査のいずれかに失敗する（開始の時刻が現在時刻より前を含む。何も変えない）" }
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
        // 過去の時刻に完成を予約すると、時計を進める時に逆行して失敗するため拒否する
        require(nowMs >= clock.tick) { "建設は現在時刻より前から始められません: ${clock.tick} > $nowMs" }
        val endsAt = nowMs + durationMs
        queue.schedule(endsAt, 0, EventPhase.CONDITION, id)
        everUsed.add(id)
        buildings[id] = Building(id, plot, use, BuildingState.UNDER_CONSTRUCTION, endsAt, emptySet(), capacity, 0L)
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
      "戻り値": { "completed": "建設・改修が完了したらtrue。関係ないイベントや古い予定はfalse" },
      "副作用": { "buildings": "状態を稼働にする（改修中で住民がいない住宅は空室にする）", "queue": "空室になった住宅の放棄の予定を追加する" }
    }
    */
    fun handleEvent(event: ScheduledEvent): Boolean {
        val due = event.payload as? AbandonmentDue
        if (due != null) return abandonIfStillVacant(due.building, event.scheduledAtMs)
        val id = event.payload as? BuildingId ?: return false
        val building = buildings[id] ?: return false
        // 撤去や別の完成予定で置き換わった古いイベントは無視する。建設中と改修中は、終わりの時刻が一致した時だけ完了させる
        val finishing = building.state == BuildingState.UNDER_CONSTRUCTION || building.state == BuildingState.RENOVATING
        if (!finishing || building.endsAtMs != event.scheduledAtMs) return false
        // 改修の完了時に住民がいない住宅は、完了の時刻から空室として放棄の予定を立てる（空室の判定を完了時にそろえる）
        if (building.state == BuildingState.RENOVATING && building.use == ZoneUse.RESIDENTIAL && building.residents.isEmpty()) {
            queue.schedule(event.scheduledAtMs + abandonAfterMs, 0, EventPhase.CONDITION, AbandonmentDue(id))
            buildings[id] = building.copy(state = BuildingState.VACANT, vacantSinceMs = event.scheduledAtMs)
            return true
        }
        buildings[id] = building.copy(state = BuildingState.OPERATING)
        return true
    }

    /*
    {
      "責務": { "abandonIfStillVacant": "放棄の予定の時刻に、まだ空室のままの建物を放棄にする" },
      "処理": ["建物が空室で、予定の時刻が空室になった時刻から放棄までの時間と一致するか調べる", "一致すれば放棄にする"],
      "引数": { "id": "建物ID", "atMs": "予定の時刻" },
      "戻り値": { "abandoned": "放棄にしたらtrue。古い予定や空室でなければfalse" },
      "副作用": { "buildings": "状態を放棄にする" }
    }
    */
    private fun abandonIfStillVacant(id: BuildingId, atMs: Long): Boolean {
        val building = buildings[id] ?: return false
        // 空室のまま、この予定の時刻（空室になった時刻から放棄までの時間）になった建物だけを放棄する
        // 空室になってから再び稼働した建物や、後から空室になった建物の古い予定は無視する
        if (building.state != BuildingState.VACANT || building.vacantSinceMs + abandonAfterMs != atMs) return false
        buildings[id] = building.copy(state = BuildingState.ABANDONED)
        return true
    }

    /*
    {
      "責務": { "beginRenovation": "稼働中の建物を改修中にし、終わりの時刻に稼働へ戻す予定を入れる" },
      "処理": [
        "建物が稼働中か調べる",
        "改修の時間が 1 以上か調べる",
        "開始の時刻が現在時刻以上か調べる",
        "終わりの時刻（今の時刻 + 改修の時間）に完了イベントを予約し、改修中にする"
      ],
      "引数": {
        "id": "建物ID",
        "nowMs": "改修を始める時刻",
        "durationMs": "改修にかかる時間（1 以上）"
      },
      "副作用": { "buildings": "状態を改修中にし、終わりの時刻を入れる", "queue": "完了イベントを追加する" },
      "エラー": { "IllegalArgumentException": "建物が無い、稼働中でない、改修の時間が 1 未満、開始の時刻が現在時刻より前" }
    }
    */
    fun beginRenovation(id: BuildingId, nowMs: Long, durationMs: Long) {
        val building = requireBuilding(id)
        require(building.state == BuildingState.OPERATING) { "稼働中の建物だけ改修できます" }
        require(durationMs >= 1) { "改修の時間は 1 以上である必要があります: $durationMs" }
        // 過去の時刻に完了を予約すると、時計を進める時に逆行して失敗するため拒否する
        require(nowMs >= clock.tick) { "改修は現在時刻より前から始められません: ${clock.tick} > $nowMs" }
        val endsAt = nowMs + durationMs
        queue.schedule(endsAt, 0, EventPhase.CONDITION, id)
        buildings[id] = building.copy(state = BuildingState.RENOVATING, endsAtMs = endsAt)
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
        require(building.state == BuildingState.OPERATING || building.state == BuildingState.VACANT || building.state == BuildingState.ABANDONED) {
            "稼働中・空室・放棄の建物だけ撤去できます"
        }
        require(building.residents.isEmpty()) { "住民がいる建物は先に退去させてください（退去 <建物番号>）" }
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
        require((building.state == BuildingState.OPERATING || building.state == BuildingState.VACANT) && building.use == ZoneUse.RESIDENTIAL) {
            "稼働中または空室の住宅にだけ入居できます"
        }
        require(citizen !in residence) { "住民は既に別の建物に住んでいます: ${citizen.raw}" }
        require(building.residents.size < building.capacity) { "定員に達しています: ${building.capacity}人" }
        residence[citizen] = id
        // 入居すると稼働する（空室だった住宅も戻る）
        buildings[id] = building.copy(state = BuildingState.OPERATING, residents = building.residents + citizen, vacantSinceMs = 0L)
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
        val remaining = building.residents - citizen
        // 住宅の住民がいなくなった稼働中の建物は空室になる（撤去できる状態）。改修中の住宅は、完了の時刻に空室として判定する
        val becomesVacant = remaining.isEmpty() && building.use == ZoneUse.RESIDENTIAL && building.state == BuildingState.OPERATING
        // 先に放棄の予定を作る（ここで失敗しても状態は変わらない）
        if (becomesVacant) queue.schedule(clock.tick + abandonAfterMs, 0, EventPhase.CONDITION, AbandonmentDue(id))
        val state = if (becomesVacant) BuildingState.VACANT else building.state
        val since = if (becomesVacant) clock.tick else building.vacantSinceMs
        buildings[id] = building.copy(state = state, residents = remaining, vacantSinceMs = since)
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
      "責務": { "residenceOf": "住民が住んでいる建物のIDを返す" },
      "処理": ["住民の入居の記録を引く"],
      "引数": { "citizen": "住民ID" },
      "戻り値": { "building": "住んでいる建物のID。住んでいなければnull" }
    }
    */
    fun residenceOf(citizen: CitizenId): BuildingId? = residence[citizen]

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
      "責務": { "buildingOnPlot": "敷地に建っている建物（ある場合）を返す" },
      "処理": ["建物の表から、その敷地の建物を探す"],
      "引数": { "plot": "敷地ID" },
      "戻り値": { "building": "建物。無ければnull" }
    }
    */
    fun buildingOnPlot(plot: PlotId): Building? = buildings.values.firstOrNull { it.plot == plot }

    /*
    {
      "責務": { "abandonAfter": "空室から放棄までの時間を返す（保存用の設定）" },
      "処理": ["設定値を返す"],
      "戻り値": { "ms": "放棄までの時間（ミリ秒）" }
    }
    */
    fun abandonAfter(): Long = abandonAfterMs

    /*
    {
      "責務": { "exportBuildings": "全ての建物の状態を、ID順の値として返す（保存用）" },
      "処理": ["建物の表の写しをID順に並べる"],
      "戻り値": { "buildings": "建物の一覧" }
    }
    */
    fun exportBuildings(): List<Building> = buildings.values.sortedBy { it.id.raw }

    /*
    {
      "責務": { "exportUsedIds": "一度でも使われた建物IDの写しを返す（保存用）" },
      "処理": ["使用済みの集合を複製して返す"],
      "戻り値": { "ids": "使用済みの建物ID" }
    }
    */
    fun exportUsedIds(): Set<BuildingId> = everUsed.toSet()

    /*
    {
      "責務": { "restoreBuildings": "保存された建物を、空の状態へ戻す（用途・敷地・定員・住民を検査する）" },
      "処理": [
        "状態が空であることを確かめる",
        "各建物の敷地が存在し、用途が一致することを確かめる",
        "敷地の重複・定員超過・住民の二重入居を確かめる",
        "建物と使用済みのIDを登録する"
      ],
      "引数": { "list": "保存された建物", "used": "使用済みの建物ID" },
      "副作用": { "buildings": "建物を追加する", "residence": "入居を記録する", "everUsed": "使用済みを記録する" },
      "エラー": { "IllegalArgumentException": "検査のいずれかに失敗する（何も変えない）" }
    }
    */
    fun restoreBuildings(list: List<Building>, used: Set<BuildingId>) {
        require(buildings.isEmpty() && residence.isEmpty()) { "建物の状態が空ではありません" }
        // 全件を検査してから、まとめて反映する（途中で失敗しても何も変えない）
        require(list.map { it.id }.toSet().size == list.size) { "建物IDが重複しています" }
        require(list.all { it.id in used }) { "使用済みでない建物IDがあります" }
        val plots = HashSet<PlotId>()
        val residents = HashMap<CitizenId, BuildingId>()
        for (building in list) {
            requireRestorable(building, plots, residents)
            plots.add(building.plot)
            building.residents.forEach { residents[it] = building.id }
        }
        list.forEach { buildings[it.id] = it.copy(residents = it.residents.toSet()) }
        residence.putAll(residents)
        everUsed.addAll(used)
    }

    /*
    {
      "責務": { "requireRestorable": "保存された一つの建物が、現在の配置と規則に合うか確かめる" },
      "処理": [
        "敷地が存在するか確かめる",
        "用途が敷地の指定と一致するか確かめる",
        "敷地に他の建物がないか確かめる",
        "定員と住民の数・二重入居を確かめる"
      ],
      "引数": {
        "building": "検査する建物",
        "plots": "ここまでに登録した敷地",
        "residents": "ここまでに登録した住民と建物"
      },
      "エラー": { "IllegalArgumentException": "いずれかに合わない" }
    }
    */
    private fun requireRestorable(building: Building, plots: Set<PlotId>, residents: Map<CitizenId, BuildingId>) {
        require(layout.hasPlot(building.plot)) { "建物の敷地がありません: ${building.plot.raw}" }
        require(zoning.zoneOf(building.plot) == building.use) { "建物の用途が敷地の指定と一致しません" }
        require(building.plot !in plots) { "同じ敷地に建物が複数あります" }
        require(building.residents.size <= building.capacity) { "住民が定員を超えています" }
        require(building.residents.none { it in residents }) { "住民が二つの建物に住んでいます" }
        require(building.use == ZoneUse.RESIDENTIAL || building.residents.isEmpty()) { "住宅以外に住民がいます" }
        // 定員は0以上、住宅は1以上（start と同じ規則）
        require(building.capacity >= 0) { "定員が負です: ${building.capacity}" }
        require(building.state != BuildingState.VACANT || building.vacantSinceMs >= 0) { "空室になった時刻が負です" }
        require(building.use != ZoneUse.RESIDENTIAL || building.capacity >= 1) { "住宅の定員が0です" }
        // 撤去中の建物には住民がいない（退去させてから撤去するため）
        require(building.state != BuildingState.DEMOLISHING || building.residents.isEmpty()) { "撤去中の建物に住民がいます" }
        require(building.state != BuildingState.VACANT || (building.use == ZoneUse.RESIDENTIAL && building.residents.isEmpty())) {
            "空室は住宅で住民がいない建物です"
        }
        // 建設中・放棄の建物には住民がいない
        require(building.state != BuildingState.UNDER_CONSTRUCTION && building.state != BuildingState.ABANDONED || building.residents.isEmpty()) {
            "建設中・放棄の建物に住民がいます"
        }
    }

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
