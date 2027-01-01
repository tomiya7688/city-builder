package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.ArrivalRecord
import com.tomiya.citybuilder.shared.EducationRecord
import com.tomiya.citybuilder.shared.GrowthRecord
import com.tomiya.citybuilder.shared.KnownWorkerRecord
import com.tomiya.citybuilder.shared.SeekingRecord
import com.tomiya.citybuilder.shared.DisasterRecord
import com.tomiya.citybuilder.shared.DistrictAssignRecord
import com.tomiya.citybuilder.shared.DistrictPolicyRecord
import com.tomiya.citybuilder.shared.ResourceReserveRecord
import com.tomiya.citybuilder.shared.ServiceDemandRecord
import com.tomiya.citybuilder.shared.ServiceFacilityRecord
import com.tomiya.citybuilder.shared.TradeRecord
import com.tomiya.citybuilder.shared.TransitLineRecord
import com.tomiya.citybuilder.shared.UtilityEdgeRecord
import com.tomiya.citybuilder.shared.UtilityNodeRecord
import com.tomiya.citybuilder.shared.EnrolledRecord
import com.tomiya.citybuilder.shared.StockRecord
import com.tomiya.citybuilder.shared.TransitRecord
import com.tomiya.citybuilder.shared.WaitRecord
import com.tomiya.citybuilder.shared.EnteredRecord
import com.tomiya.citybuilder.shared.PlacementRecord
import com.tomiya.citybuilder.shared.BuildingRecord
import com.tomiya.citybuilder.shared.CellRecord
import com.tomiya.citybuilder.shared.EntityId
import com.tomiya.citybuilder.shared.EntityRecord
import com.tomiya.citybuilder.shared.EventRecord
import com.tomiya.citybuilder.shared.HouseholdRecord
import com.tomiya.citybuilder.shared.OccupancyRecord
import com.tomiya.citybuilder.shared.PlotRecord
import com.tomiya.citybuilder.shared.RouteRecord
import com.tomiya.citybuilder.shared.WorldSnapshot
import com.tomiya.citybuilder.shared.ZoneFlowRecord
import com.tomiya.citybuilder.shared.WorkplaceRecord
import com.tomiya.citybuilder.shared.ZoneRecord

/*
{
  "責務": { "WorldSnapshotter": "都市の正規状態を保存用の値へ書き出し、検査しながら復元する" },
  "フィールド": {},
  "処理": [
    "全部品の状態を保存用の値へ書き出す",
    "保存用の値から、配置・建物・予約・経路・台帳を順に作り直す",
    "予約と建物の完成予定がイベントキューの予定と一致するか確かめる"
  ],
  "副作用": {},
  "補足": [
    "セーブ境界（イベント処理の完了点）でだけ呼ぶ",
    "交通の網（境界）は保存しない。復元では同じ網を渡す",
    "イベントの内容は整数・個体ID・建物IDのみ保存できる（それ以外は例外）"
  ]
}
*/
final class WorldSnapshotter {

    /*
    {
      "責務": { "capture": "都市の正規状態を保存用の値へ書き出す。状態は変えない" },
      "処理": ["個体・イベント・地形・配置・用途・建物・到達予約・経路・占有・在庫・待機列を書き出す"],
      "引数": { "parts": "都市の部品", "employment": "勤務先の登録（無ければ勤務者は保存しない）", "inventory": "在庫の台帳（無ければ在庫は保存しない）", "waiting": "待機列の台帳（無ければ待機列は保存しない）" },
      "戻り値": { "snapshot": "保存用の値" },
      "エラー": { "IllegalArgumentException": "保存できない内容のイベントがある" }
    }
    */
    fun capture(
        parts: WorldParts,
        employment: EmploymentRegistry? = null,
        inventory: InventoryLedger? = null,
        waiting: WaitingLedger? = null,
        traffic: TrafficWorld? = null,
        education: EducationLedger? = null,
        growth: BuildingGrowth? = null,
        reassignment: WorkplaceReassignment? = null,
        utilities: CityUtilities? = null,
        services: CityServices? = null,
        climate: CityClimate? = null,
        resources: CityResources? = null,
        externalPort: ExternalPortLedger? = null,
        districts: DistrictRegistry? = null,
        disasters: DisasterTracker? = null,
        transit: TransitNetwork? = null,
        commands: CityCommands? = null,
    ): WorldSnapshot {
        val expansion = commands?.exportExpansion() ?: (0L to 0)
        val trafficState = traffic?.state()
        val reassignState = reassignment?.exportState()
        val educationState = education?.exportState()
        val growthState = growth?.exportState()
        val state = parts.queue.exportState()
        val layout = parts.layout.exportLayout()
        val terrain = parts.layout.terrainGrid()
        return WorldSnapshot(
            tick = parts.clock.tick,
            entities = parts.registry.allIds().sortedBy { it.raw }.map { id ->
                val key = parts.registry.keyOf(id) ?: throw IllegalStateException("正規状態に無い個体: ${id.raw}")
                EntityRecord(id.raw, key.segmentId, key.nextBoundaryId, key.travelModelRevision)
            },
            nextSequence = state.nextSequence,
            lastPopped = state.lastPopped?.let { toRecord(it) },
            instantPopCount = state.eventsAtLastInstant,
            events = state.events.map { toRecord(it) },
            terrainWidth = terrain.width,
            terrainHeight = terrain.height,
            water = terrain.waterCells().sortedWith(compareBy({ it.x }, { it.y })).map { CellRecord(it.x, it.y) },
            roadsHorizontal = layout.horizontalRoads.sortedWith(compareBy({ it.x }, { it.y })).map { CellRecord(it.x, it.y) },
            roadsVertical = layout.verticalRoads.sortedWith(compareBy({ it.x }, { it.y })).map { CellRecord(it.x, it.y) },
            plots = layout.plots.entries.sortedBy { it.key.raw }.map { (id, rect) ->
                PlotRecord(id.raw, rect.origin.x, rect.origin.y, rect.width, rect.height)
            },
            zones = parts.zoning.exportZones().entries.sortedBy { it.key.raw }.map { ZoneRecord(it.key.raw, it.value.ordinal) },
            buildings = parts.lifecycle.exportBuildings().map { b ->
                BuildingRecord(b.id.raw, b.plot.raw, b.use.ordinal, b.state.ordinal, b.endsAtMs, b.capacity, b.residents.map { it.raw }.sorted(), b.vacantSinceMs)
            },
            usedBuildingIds = parts.lifecycle.exportUsedIds().map { it.raw }.sorted(),
            arrivals = parts.scheduler.exportArrivals().map { a ->
                ArrivalRecord(
                    a.entity.raw,
                    a.prediction.segmentLengthMm,
                    a.prediction.anchorAtMs,
                    a.prediction.traveledAtAnchorMicroMm,
                    a.prediction.speedMmPerSecond,
                    a.sequence,
                )
            },
            routes = parts.routes.exportRoutes().entries.sortedBy { it.key.raw }.map { (id, route) ->
                RouteRecord(id.raw, route.destination.raw, route.revision, route.boundaries?.map { it.id.raw })
            },
            closedBoundaries = parts.routes.closedBoundaries().map { it.raw }.sorted(),
            occupancy = parts.ledger.exportOccupancy().entries.sortedWith(compareBy({ it.key.first.raw }, { it.key.second?.raw ?: -1L })).map { (key, count) ->
                OccupancyRecord(key.first.raw, key.second?.raw ?: -1L, count)
            },
            zoneFlows = parts.ledger.exportZoneFlows().entries.sortedBy { it.key.raw }.map { ZoneFlowRecord(it.key.raw, it.value.raw) },
            households = parts.households.exportHouseholds().entries.sortedBy { it.key.raw }.map { (id, citizens) ->
                HouseholdRecord(id.raw, citizens.map { it.raw }.sorted())
            },
            workplaces = (employment?.exportWorkplaces() ?: emptyMap()).entries.sortedBy { it.key.raw }.map { (citizen, building) ->
                WorkplaceRecord(citizen.raw, building.raw)
            },
            stock = (inventory?.exportStock() ?: emptyMap()).entries
                .sortedWith(compareBy({ it.key.first.raw }, { it.key.second.ordinal }))
                .map { (key, amount) -> StockRecord(key.first.raw, key.second.name, amount) },
            transit = (inventory?.exportTransit() ?: emptyMap()).entries
                .sortedBy { it.key.ordinal }
                .map { (good, amount) -> TransitRecord(good.name, amount) },
            enrolled = (educationState?.first ?: emptyList()).map { EnrolledRecord(it.citizen.raw, it.sinceMs, if (it.higher) 1 else 0) },
            education = (educationState?.second ?: emptyMap()).entries.sortedBy { it.key.raw }.map { (citizen, level) ->
                EducationRecord(citizen.raw, level.ordinal)
            },
            growth = growthRecords(growthState),
            reassignKnown = (reassignState?.first ?: emptyMap()).entries.sortedBy { it.key.raw }
                .map { (citizen, building) -> KnownWorkerRecord(citizen.raw, building.raw) },
            seeking = (reassignState?.second ?: emptySet()).sortedBy { it.raw }.map { SeekingRecord(it.raw) },
            abandonAfterMs = parts.lifecycle.abandonAfter(),
            treasuryBalance = parts.treasury.balance(),
            waiting = (trafficState?.waiters ?: waiting?.exportWaiters() ?: emptyList()).map {
                WaitRecord(it.segment.raw, it.id.raw, it.target.raw, it.sinceMs, it.headSinceMs)
            },
            trafficPlacements = (trafficState?.placements ?: emptyMap()).entries.sortedBy { it.key.raw }.map { (id, p) ->
                PlacementRecord(id.raw, p.segment.raw, p.state.ordinal, p.revision)
            },
            trafficOccupancy = (trafficState?.occupancy ?: emptyMap()).entries
                .sortedWith(compareBy({ it.key.first.raw }, { it.key.second?.raw ?: -1L }))
                .map { (key, count) -> OccupancyRecord(key.first.raw, key.second?.raw ?: -1L, count) },
            trafficFlows = (trafficState?.flows ?: emptyMap()).entries.sortedBy { it.key.raw }.map { ZoneFlowRecord(it.key.raw, it.value.raw) },
            trafficEntered = (trafficState?.entered ?: emptyMap()).entries.sortedBy { it.key.raw }.map { EnteredRecord(it.key.raw, it.value?.raw ?: -1L) },
            utilityNodes = utilityNodeRecords(utilities),
            utilityEdges = utilityEdgeRecords(utilities),
            serviceFacilities = services?.exportFacilities()?.map { ServiceFacilityRecord(it.first.ordinal, it.second.raw, it.third) } ?: emptyList(),
            serviceDemands = services?.exportDemands()?.entries?.sortedBy { it.key.ordinal }?.map { ServiceDemandRecord(it.key.ordinal, it.value) } ?: emptyList(),
            climateSeason = climate?.snapshot()?.season?.ordinal ?: 0,
            climateWeather = climate?.snapshot()?.weather?.ordinal ?: 0,
            resources = resources?.exportReserves()?.map { ResourceReserveRecord(it.first.raw, it.second.ordinal, it.third) } ?: emptyList(),
            tradeRecords = tradeRecordsOf(externalPort),
            portVisitors = externalPort?.totalVisitors() ?: 0L,
            districtPolicies = districts?.exportPolicies()?.entries?.sortedBy { it.key.raw }?.map { (id, p) ->
                DistrictPolicyRecord(id.raw, p.taxAdjustmentPercent, if (p.ecoFriendly) 1 else 0, if (p.priorityServices) 1 else 0)
            } ?: emptyList(),
            districtAssignments = districts?.exportAssignments()?.entries?.sortedBy { it.key.raw }?.map { (b, d) ->
                DistrictAssignRecord(b.raw, d.raw)
            } ?: emptyList(),
            disasters = disasters?.exportAll()?.map { d ->
                DisasterRecord(d.id.raw, d.kind.ordinal, d.severity, if (d.active) 1 else 0, d.affectedBuildings.map { it.raw }.sorted())
            } ?: emptyList(),
            transitLines = transit?.exportLines()?.map { line ->
                TransitLineRecord(line.id.raw, line.mode.ordinal, line.vehicleCapacity, line.stops.map { it.raw })
            } ?: emptyList(),
            expansionPeriod = expansion.first,
            expansionsThisPeriod = expansion.second,
        )
    }

    /*
    {
      "責務": { "restore": "保存用の値から都市の部品を作り直し、整合を検査する" },
      "処理": [
        "キューを、時刻が現在時刻以降であることを確かめて作る",
        "網の境界を解決し、地形・道路・敷地・用途を作る",
        "建物を検査して作る（完成予定がキューにあるか確かめる）",
        "到達予約を検査して作る（キューの予約と一致するか確かめる）",
        "経路と台帳を作る"
      ],
      "引数": {
        "snapshot": "保存用の値",
        "graph": "保存に対応する交通の網（境界の定義）"
      },
      "戻り値": { "parts": "復元された都市の部品" },
      "エラー": { "IllegalArgumentException": "保存値の整合が取れない（何も残さない）", "IllegalStateException": "復元の内部の不整合" }
    }
    */
    fun restore(snapshot: WorldSnapshot, graph: TrafficGraph): WorldParts {
        checkUnique(snapshot)
        // 未取出しの予約は現在時刻以降、直前の取り出しは現在時刻以前でなければ時刻が逆行する
        require(snapshot.events.all { it.scheduledAtMs >= snapshot.tick }) { "時刻が現在時刻より前の予約があります" }
        require(snapshot.lastPopped?.let { it.scheduledAtMs <= snapshot.tick } ?: true) { "直前の取り出しが現在時刻より後です" }
        // 直前の取り出しが無いときは同時刻の件数も0、あるときは1以上
        require((snapshot.lastPopped == null) == (snapshot.instantPopCount == 0)) { "直前の取り出しと同時刻の件数が矛盾します" }
        val clock = SimulationClock(snapshot.tick)
        val registry = GroupRegistry()
        snapshot.entities.forEach { record ->
            registry.register(EntityId(record.id), GroupKey(record.segmentId, record.nextBoundaryId, record.travelModelRevision))
        }
        val queue = EventQueue.fromState(
            EventQueueState(
                events = snapshot.events.map { toEvent(it) },
                nextSequence = snapshot.nextSequence,
                lastPopped = snapshot.lastPopped?.let { toEvent(it) },
                eventsAtLastInstant = snapshot.instantPopCount,
            ),
        )
        val terrain = TerrainGrid(snapshot.terrainWidth, snapshot.terrainHeight, snapshot.water.map { CellPos(it.x, it.y) }.toSet())
        val layout = CityLayout(terrain)
        layout.restoreRoads(
            snapshot.roadsHorizontal.map { CellPos(it.x, it.y) }.toSet(),
            snapshot.roadsVertical.map { CellPos(it.x, it.y) }.toSet(),
        )
        snapshot.plots.forEach { p ->
            layout.placePlot(PlotId(p.id), PlotRect(CellPos(p.x, p.y), p.width, p.height))
        }
        val zoning = ZoningMap()
        snapshot.zones.forEach { zoning.setZone(PlotId(it.plot), useOf(it.use)) }
        val lifecycle = BuildingLifecycle(queue, layout, zoning, clock, snapshot.abandonAfterMs)
        lifecycle.restoreBuildings(snapshot.buildings.map { toBuilding(it) }, snapshot.usedBuildingIds.map { BuildingId(it) }.toSet())
        checkBuildingCompletions(snapshot, lifecycle)
        // 到達予約の区間長は、個体の所在する区間の長さと一致しなければならない（網が分かる区間のみ照合）
        for (arrival in snapshot.arrivals) {
            val key = registry.keyOf(EntityId(arrival.entity))
                ?: throw IllegalArgumentException("到達予約の個体が登録にありません: ${arrival.entity}")
            val segment = graph.segment(SegmentId(key.segmentId))
            require(segment == null || segment.lengthMm == arrival.segmentLengthMm) {
                "到達予約の区間長が網と一致しません: ${arrival.entity}"
            }
        }
        val scheduler = ArrivalScheduler(queue)
        scheduler.restoreArrivals(snapshot.arrivals.map { toArrival(it) })
        checkArrivals(snapshot)
        val routes = TripRouteTable()
        routes.restoreState(
            snapshot.routes.associate { r -> EntityId(r.entity) to toRoute(r, graph) },
            snapshot.closedBoundaries.map { BoundaryId(it) }.toSet(),
        )
        val ledger = CapacityLedger(graph)
        // 流れの境界は、その競合領域を指していなければならない
        for (flow in snapshot.zoneFlows) {
            val boundary = resolveBoundary(graph, flow.boundary)
            require(boundary.conflictZone?.raw == flow.zone) { "流れの境界が競合領域と一致しません: ${flow.zone}" }
        }
        ledger.restoreState(
            snapshot.occupancy.associate { o -> (SegmentId(o.segment) to zoneOrNull(o.zone)) to o.count },
            snapshot.zoneFlows.associate { f -> ConflictZoneId(f.zone) to resolveBoundary(graph, f.boundary).id },
        )
        val households = HouseholdRegistry()
        households.restoreHouseholds(
            snapshot.households.associate { HouseholdId(it.id) to it.members.map { m -> CitizenId(m) }.toSet() },
        )
        return WorldParts(clock, registry, queue, graph, layout, zoning, lifecycle, scheduler, routes, ledger, households, Treasury(snapshot.treasuryBalance))
    }

    /*
    {
      "責務": { "restoreEmployment": "保存された勤務先を、復元した建物の上に作り直す（勤務先の条件を検査する）" },
      "処理": ["雇用数を与えて勤務先の登録を作る", "保存の住民と勤務先を一件ずつ割り当てる（建物の状態と雇用の空きを検査する）"],
      "引数": {
        "snapshot": "保存値",
        "parts": "復元した都市の部品",
        "jobsPerBuilding": "一棟あたりの雇用数（バランスデータ）"
      },
      "戻り値": { "employment": "復元した勤務先の登録" },
      "エラー": { "IllegalArgumentException": "勤務先が稼働中の非住宅でない、雇用の空きを超える、住民が二度現れる" }
    }
    */
    fun restoreEducation(snapshot: WorldSnapshot, schoolSeats: Long): EducationLedger {
        // 在学の行と段階の行は別々に検査し、重なりは台帳が拒否する
        val ledger = EducationLedger(schoolSeats)
        val levels = snapshot.education.associate { e ->
            CitizenId(e.citizen) to (EducationLevel.entries.getOrNull(e.level)
                ?: throw IllegalArgumentException("未知の教育の段階です: ${e.level}"))
        }
        require(levels.size == snapshot.education.size) { "教育の段階の行が重複しています" }
        val entries = snapshot.enrolled.map { e ->
            EducationLedger.EnrollmentEntry(CitizenId(e.citizen), e.sinceMs, parseFlag(e.higher))
        }
        ledger.restoreState(entries, levels)
        return ledger
    }

    /*
    {
      "責務": { "growthRecords": "建物の成長の写しを、保存の行（建物IDの昇順）に変える" },
      "処理": ["レベルと回数の両方に現れる建物を集める", "建物IDの昇順に、レベル（無ければ1）と回数（無ければ0）を書く"],
      "引数": { "state": "成長の写し（無ければ空）" },
      "戻り値": { "records": "保存の行" },
      "副作用": {}
    }
    */
    private fun growthRecords(state: Pair<Map<BuildingId, Int>, Map<BuildingId, Int>>?): List<GrowthRecord> {
        if (state == null) return emptyList()
        val ids = (state.first.keys + state.second.keys).sortedBy { it.raw }
        return ids.map { id -> GrowthRecord(id.raw, state.first[id] ?: 1, state.second[id] ?: 0) }
    }

    /*
    {
      "責務": { "restoreGrowth": "保存された建物の成長を、空の成長へ戻す" },
      "処理": ["保存の行をレベルと回数の写しに分ける", "成長の台帳へ戻す（検査は台帳が行う）"],
      "引数": { "snapshot": "保存された状態", "growth": "戻す先の空の成長" },
      "戻り値": { "growth": "戻した成長" },
      "エラー": { "IllegalArgumentException": "レベル・回数が範囲外、存在しない建物、成長が空でない" }
    }
    */
    fun restoreGrowth(snapshot: WorldSnapshot, growth: BuildingGrowth): BuildingGrowth {
        val levels = snapshot.growth.associate { BuildingId(it.building) to it.level }
        val streaks = snapshot.growth.associate { BuildingId(it.building) to it.streak }
        require(levels.size == snapshot.growth.size) { "成長の行が重複しています" }
        growth.restoreState(levels, streaks)
        return growth
    }

    /*
    {
      "責務": { "restoreReassignment": "保存された再配属の状態（前回の勤務者と求職中）を作り直す" },
      "処理": ["行の住民IDが重複していないか確かめる", "空の再配属を作り、状態を戻す（検査は再配属が行う）"],
      "引数": {
        "snapshot": "保存された状態",
        "employment": "復元済みの勤務先の登録（参照のみ）",
        "lifecycle": "建物の状態（参照のみ）"
      },
      "戻り値": { "reassignment": "戻した再配属" },
      "副作用": {},
      "エラー": { "IllegalArgumentException": "住民IDが重複、または求職中の住民が前回の勤務者にもいる" }
    }
    */
    fun restoreReassignment(
        snapshot: WorldSnapshot,
        employment: EmploymentRegistry,
        lifecycle: BuildingLifecycle,
    ): WorkplaceReassignment {
        require(snapshot.reassignKnown.map { it.citizen }.toSet().size == snapshot.reassignKnown.size) { "前回の勤務者が重複しています" }
        require(snapshot.seeking.map { it.citizen }.toSet().size == snapshot.seeking.size) { "求職中の住民が重複しています" }
        val reassignment = WorkplaceReassignment(employment, lifecycle)
        reassignment.restoreState(
            snapshot.reassignKnown.associate { CitizenId(it.citizen) to BuildingId(it.building) },
            snapshot.seeking.map { CitizenId(it.citizen) }.toSet(),
        )
        return reassignment
    }

    /*
    {
      "責務": { "parseFlag": "保存の 0/1 を真偽に戻す" },
      "引数": { "value": "0 または 1" },
      "戻り値": { "flag": "真偽" },
      "エラー": { "IllegalArgumentException": "0 でも 1 でもない" }
    }
    */
    private fun parseFlag(value: Int): Boolean = when (value) {
        0 -> false
        1 -> true
        else -> throw IllegalArgumentException("真偽の値が不正です: $value")
    }

    fun restoreInventory(snapshot: WorldSnapshot): InventoryLedger {
        require(snapshot.stock.map { it.building to it.good }.toSet().size == snapshot.stock.size) { "在庫の組が重複しています" }
        require(snapshot.transit.map { it.good }.toSet().size == snapshot.transit.size) { "輸送中の商品が重複しています" }
        val ledger = InventoryLedger()
        snapshot.stock.forEach { ledger.deposit(BuildingId(it.building), goodOf(it.good), it.amount) }
        snapshot.transit.forEach { ledger.restoreTransit(goodOf(it.good), it.amount) }
        return ledger
    }

    /*
    {
      "責務": { "utilityNodeRecords": "全インフラ系統のノード状態を保存用の行に変換する" },
      "引数": { "utilities": "都市インフラ（無ければ空）" },
      "戻り値": { "List<UtilityNodeRecord>": "種類と建物ID昇順のノード行一覧" }
    }
    */
    private fun utilityNodeRecords(utilities: CityUtilities?): List<UtilityNodeRecord> {
        if (utilities == null) return emptyList()
        val result = ArrayList<UtilityNodeRecord>()
        for (kind in UtilityKind.entries) {
            utilities.network(kind).exportNodes().forEach { node ->
                result.add(UtilityNodeRecord(kind.ordinal, node.building.raw, node.supply, node.demand))
            }
        }
        return result
    }

    /*
    {
      "責務": { "utilityEdgeRecords": "全インフラ系統の接続辺を保存用の行に変換する" },
      "引数": { "utilities": "都市インフラ（無ければ空）" },
      "戻り値": { "List<UtilityEdgeRecord>": "種類と建物ID昇順の辺行一覧" }
    }
    */
    private fun utilityEdgeRecords(utilities: CityUtilities?): List<UtilityEdgeRecord> {
        if (utilities == null) return emptyList()
        val result = ArrayList<UtilityEdgeRecord>()
        for (kind in UtilityKind.entries) {
            utilities.network(kind).exportEdges().forEach { (a, b) ->
                result.add(UtilityEdgeRecord(kind.ordinal, a.raw, b.raw))
            }
        }
        return result
    }

    /*
    {
      "責務": { "restoreUtilities": "保存されたインフラ接続網のノードと辺を検証して復元する" },
      "引数": { "snapshot": "保存された都市の状態" },
      "戻り値": { "CityUtilities": "復元されたインフラ接続網" },
      "エラー": { "IllegalArgumentException": "未知の種類、重複ノード、負の供給・需要、自己ループ" }
    }
    */
    fun restoreUtilities(snapshot: WorldSnapshot): CityUtilities {
        val utilities = CityUtilities()
        val seenNodes = HashSet<Pair<Int, Long>>()
        for (node in snapshot.utilityNodes) {
            val kind = utilityKindOf(node.kind)
            require(seenNodes.add(node.kind to node.building)) { "インフラノードが重複しています: kind=${node.kind}, building=${node.building}" }
            val network = utilities.network(kind)
            val id = BuildingId(node.building)
            network.setSupply(id, node.supply)
            network.setDemand(id, node.demand)
        }
        for (edge in snapshot.utilityEdges) {
            val kind = utilityKindOf(edge.kind)
            utilities.network(kind).connect(BuildingId(edge.a), BuildingId(edge.b))
        }
        return utilities
    }

    /*
    {
      "責務": { "utilityKindOf": "保存の序数から UtilityKind を復元する" },
      "引数": { "raw": "インフラ種類の序数" },
      "戻り値": { "UtilityKind": "対応するインフラ種類" },
      "エラー": { "IllegalArgumentException": "未知の序数" }
    }
    */
    private fun utilityKindOf(raw: Int): UtilityKind =
        UtilityKind.entries.getOrNull(raw) ?: throw IllegalArgumentException("未知のインフラ種類です: $raw")

    /*
    {
      "責務": { "restoreServices": "保存された公共サービスの施設能力と需要を検証して復元する" }
    }
    */
    fun restoreServices(snapshot: WorldSnapshot): CityServices {
        val services = CityServices()
        val seenFacilities = HashSet<Pair<Int, Long>>()
        for (record in snapshot.serviceFacilities) {
            val kind = PublicServiceKind.entries.getOrNull(record.kind)
                ?: throw IllegalArgumentException("未知の公共サービス種類です: ${record.kind}")
            require(seenFacilities.add(record.kind to record.building)) { "公共サービス施設が重複しています: kind=${record.kind}, building=${record.building}" }
            services.setFacilityCapacity(kind, BuildingId(record.building), record.capacity)
        }
        val seenDemands = HashSet<Int>()
        for (record in snapshot.serviceDemands) {
            val kind = PublicServiceKind.entries.getOrNull(record.kind)
                ?: throw IllegalArgumentException("未知の公共サービス種類です: ${record.kind}")
            require(seenDemands.add(record.kind)) { "公共サービス需要が重複しています: kind=${record.kind}" }
            services.setDemand(kind, record.demand)
        }
        return services
    }

    /*
    {
      "責務": { "tradeRecordsOf": "域外貿易の輸出入記録を決定順のリストにする" }
    }
    */
    private fun tradeRecordsOf(port: ExternalPortLedger?): List<TradeRecord> {
        if (port == null) return emptyList()
        val imports = port.exportImports().entries.sortedBy { it.key.ordinal }.map { TradeRecord(0, it.key.name, it.value) }
        val exports = port.exportExports().entries.sortedBy { it.key.ordinal }.map { TradeRecord(1, it.key.name, it.value) }
        return imports + exports
    }

    /*
    {
      "責務": { "restoreClimate": "保存値から季節と天候を復元する" }
    }
    */
    fun restoreClimate(snapshot: WorldSnapshot): CityClimate {
        val season = Season.entries.getOrNull(snapshot.climateSeason)
            ?: throw IllegalArgumentException("未知の季節です: ${snapshot.climateSeason}")
        val weather = WeatherKind.entries.getOrNull(snapshot.climateWeather)
            ?: throw IllegalArgumentException("未知の天候です: ${snapshot.climateWeather}")
        return CityClimate(season, weather)
    }

    /*
    {
      "責務": { "restoreResources": "保存値から資源埋蔵量を復元する" }
    }
    */
    fun restoreResources(snapshot: WorldSnapshot): CityResources {
        val resources = CityResources()
        for (record in snapshot.resources) {
            val kind = ResourceKind.entries.getOrNull(record.kind)
                ?: throw IllegalArgumentException("未知の資源種類です: ${record.kind}")
            resources.setReserve(PlotId(record.plot), kind, record.amount)
        }
        return resources
    }

    /*
    {
      "責務": { "restoreExternalPort": "保存値から域外貿易・来訪者記録を復元する" }
    }
    */
    fun restoreExternalPort(snapshot: WorldSnapshot): ExternalPortLedger {
        val port = ExternalPortLedger()
        for (record in snapshot.tradeRecords) {
            val good = goodOf(record.good)
            if (parseFlag(record.isExport)) port.recordExport(good, record.amount) else port.recordImport(good, record.amount)
        }
        port.recordVisitors(snapshot.portVisitors)
        return port
    }

    /*
    {
      "責務": { "restoreDistricts": "保存値から地区政策と建物割当を復元する" }
    }
    */
    fun restoreDistricts(snapshot: WorldSnapshot): DistrictRegistry {
        val districts = DistrictRegistry()
        for (record in snapshot.districtPolicies) {
            districts.setPolicy(
                DistrictId(record.district),
                DistrictPolicy(record.taxAdjustment, parseFlag(record.ecoFriendly), parseFlag(record.priorityServices)),
            )
        }
        for (record in snapshot.districtAssignments) {
            districts.assignBuilding(BuildingId(record.building), DistrictId(record.district))
        }
        return districts
    }

    /*
    {
      "責務": { "restoreDisasters": "保存値から災害記録を復元する" }
    }
    */
    fun restoreDisasters(snapshot: WorldSnapshot): DisasterTracker {
        val tracker = DisasterTracker()
        for (record in snapshot.disasters) {
            val kind = DisasterKind.entries.getOrNull(record.kind)
                ?: throw IllegalArgumentException("未知の災害種類です: ${record.kind}")
            tracker.restoreIncident(
                DisasterIncident(
                    DisasterId(record.id),
                    kind,
                    record.severity,
                    record.affected.map { BuildingId(it) }.toSet(),
                    parseFlag(record.active),
                ),
            )
        }
        return tracker
    }

    /*
    {
      "責務": { "restoreTransit": "保存値から公共交通路線を復元する" }
    }
    */
    fun restoreTransit(snapshot: WorldSnapshot): TransitNetwork {
        val transit = TransitNetwork()
        for (record in snapshot.transitLines) {
            val mode = TransitMode.entries.getOrNull(record.mode)
                ?: throw IllegalArgumentException("未知の交通種別です: ${record.mode}")
            transit.registerLine(
                TransitLine(
                    TransitLineId(record.id),
                    mode,
                    record.stops.map { TransitStopId(it) },
                    record.capacity,
                ),
            )
        }
        return transit
    }

    /*
    {
      "責務": { "restoreWaiting": "保存された待機列を、空の待機台帳へ戻す" },
      "処理": ["保存の行を待機列の行に写す", "台帳へ列の順に戻す（検査は台帳が行う）"],
      "引数": { "snapshot": "保存された状態", "graph": "区間の存在を検査する交通グラフ" },
      "戻り値": { "waiting": "復元した待機列の台帳" },
      "エラー": { "IllegalArgumentException": "未知の区間・待ち先、個体の二重、停止時刻の不一致" }
    }
    */
    fun restoreWaiting(snapshot: WorldSnapshot, graph: TrafficGraph): WaitingLedger {
        val ledger = WaitingLedger(graph)
        ledger.restoreWaiters(snapshot.waiting.map {
            WaitingLedger.WaitingEntry(SegmentId(it.segment), EntityId(it.entity), SegmentId(it.target), it.sinceMs, it.headSinceMs)
        })
        return ledger
    }

    /*
    {
      "責務": { "restoreTraffic": "保存された交通の世界の状態から、交通の世界を作り直す" },
      "処理": ["保存の行を交通の世界の状態に写す", "空の交通の世界へ戻す（検査は交通の世界が行う）"],
      "引数": { "snapshot": "保存された状態", "graph": "区間の存在を検査する交通グラフ" },
      "戻り値": { "traffic": "復元した交通の世界" },
      "エラー": { "IllegalArgumentException": "保存の内容が交通の世界の検査に合わない" }
    }
    */
    fun restoreTraffic(snapshot: WorldSnapshot, graph: TrafficGraph): TrafficWorld {
        val placements = snapshot.trafficPlacements.associate { p ->
            EntityId(p.entity) to EntityPlacement(SegmentId(p.segment), MoveState.entries.getOrNull(p.state) ?: throw IllegalArgumentException("未知の移動の状態です: ${p.state}"), p.revision)
        }
        val state = TrafficState(
            placements = placements,
            occupancy = snapshot.trafficOccupancy.associate { o -> (SegmentId(o.segment) to zoneOrNull(o.zone)) to o.count },
            flows = snapshot.trafficFlows.associate { f -> ConflictZoneId(f.zone) to BoundaryId(f.boundary) },
            waiters = snapshot.waiting.map { WaitingLedger.WaitingEntry(SegmentId(it.segment), EntityId(it.entity), SegmentId(it.target), it.sinceMs, it.headSinceMs) },
            entered = snapshot.trafficEntered.associate { e -> EntityId(e.entity) to zoneOrNull(e.zone) },
        )
        return TrafficWorld(graph).also { it.load(state) }
    }

    private fun goodOf(name: String): GoodCategory =
        GoodCategory.entries.firstOrNull { it.name == name } ?: throw IllegalArgumentException("未知の商品です: $name")

    fun restoreEmployment(snapshot: WorldSnapshot, parts: WorldParts, jobsPerBuilding: Int): EmploymentRegistry {
        require(snapshot.workplaces.map { it.citizen }.toSet().size == snapshot.workplaces.size) { "勤務者が重複しています" }
        val employment = EmploymentRegistry(parts.lifecycle, jobsPerBuilding)
        snapshot.workplaces.forEach { employment.assign(CitizenId(it.citizen), BuildingId(it.building)) }
        return employment
    }

    /*
    {
      "責務": { "checkUnique": "同じ項目が二度現れる保存（同じIDや同じ組）を拒否する" },
      "処理": ["個体・敷地・建物・経路・到達予約・世帯・用途・流れのIDが一意か確かめる"],
      "引数": { "snapshot": "保存値" },
      "エラー": { "IllegalArgumentException": "同じIDが二度現れる" }
    }
    */
    private fun checkUnique(snapshot: WorldSnapshot) {
        require(snapshot.entities.map { it.id }.toSet().size == snapshot.entities.size) { "個体IDが重複しています" }
        require(snapshot.plots.map { it.id }.toSet().size == snapshot.plots.size) { "敷地IDが重複しています" }
        require(snapshot.zones.map { it.plot }.toSet().size == snapshot.zones.size) { "敷地の用途が重複しています" }
        require(snapshot.buildings.map { it.id }.toSet().size == snapshot.buildings.size) { "建物IDが重複しています" }
        require(snapshot.routes.map { it.entity }.toSet().size == snapshot.routes.size) { "経路の個体が重複しています" }
        require(snapshot.arrivals.map { it.entity }.toSet().size == snapshot.arrivals.size) { "到達予約の個体が重複しています" }
        require(snapshot.households.map { it.id }.toSet().size == snapshot.households.size) { "世帯IDが重複しています" }
        require(snapshot.workplaces.map { it.citizen }.toSet().size == snapshot.workplaces.size) { "勤務者が重複しています" }
        require(snapshot.zoneFlows.map { it.zone }.toSet().size == snapshot.zoneFlows.size) { "流れの競合領域が重複しています" }
    }

    /*
    {
      "責務": { "checkBuildingCompletions": "建設中・改修中の建物に、対応する完了予定がイベントにあるか確かめる" },
      "処理": ["建設中の建物ごとに、建物IDと完成時刻が一致するイベントを探す"],
      "引数": { "snapshot": "保存値", "lifecycle": "復元した建物" },
      "エラー": { "IllegalArgumentException": "完成予定のイベントが無い" }
    }
    */
    private fun checkBuildingCompletions(snapshot: WorldSnapshot, lifecycle: BuildingLifecycle) {
        val completions = snapshot.events.filter { it.payloadKind == KIND_BUILDING }.map { it.payload to it.scheduledAtMs }.toSet()
        for (building in lifecycle.exportBuildings()) {
            if (building.state == BuildingState.UNDER_CONSTRUCTION || building.state == BuildingState.RENOVATING) {
                require((building.id.raw to building.endsAtMs) in completions) {
                    "建設中の建物に完成予定がありません: ${building.id.raw}"
                }
            }
        }
        // 逆向き: 完成予定のイベントは、建設中の建物に対応していなければならない
        val constructing = lifecycle.exportBuildings()
            .filter { it.state == BuildingState.UNDER_CONSTRUCTION || it.state == BuildingState.RENOVATING }
            .map { it.id.raw to it.endsAtMs }.toSet()
        require(completions == constructing) { "完成予定のイベントが建設中の建物と一致しません" }
    }

    /*
    {
      "責務": { "checkArrivals": "到達予約が、対応するイベントの予定時刻と一致するか確かめる" },
      "処理": ["予約ごとに、順序番号が同じ個体の到達イベントを探し、時刻を比べる"],
      "引数": { "snapshot": "保存値" },
      "エラー": { "IllegalArgumentException": "予約の時刻がイベントの時刻と一致しない" }
    }
    */
    private fun checkArrivals(snapshot: WorldSnapshot) {
        val bySequence = snapshot.events.associateBy { it.stableSequence }
        // 逆向き: 到達イベントはすべて到達予約に対応していなければならない
        val arrivalSequences = snapshot.arrivals.map { it.sequence }.toSet()
        val entityEvents = snapshot.events.filter { it.payloadKind == KIND_ENTITY }.map { it.stableSequence }.toSet()
        require(entityEvents == arrivalSequences) { "到達イベントが到達予約と一致しません" }
        for (arrival in snapshot.arrivals) {
            val event = bySequence[arrival.sequence]
            require(event != null && event.payloadKind == KIND_ENTITY && event.payload == arrival.entity) {
                "到達予約に対応するイベントがありません: ${arrival.entity}"
            }
            val predicted = TravelPrediction(arrival.segmentLengthMm, arrival.anchorAtMs, arrival.traveledMicroMm, arrival.speedMmPerSecond).arrivalAtMs()
            require(event.scheduledAtMs == predicted) { "到達予約の時刻がイベントの時刻と一致しません: ${arrival.entity}" }
        }
    }

    // 保存の経路を、網の境界に解決して作る
    private fun toRoute(record: RouteRecord, graph: TrafficGraph): TripRoute {
        val boundaries = record.boundaries?.map { resolveBoundary(graph, it) }
        return TripRoute(SegmentId(record.destination), record.revision, boundaries)
    }

    // 境界の番号を網から解決する（無ければ整合違反）
    private fun resolveBoundary(graph: TrafficGraph, raw: Long): Boundary =
        graph.boundary(BoundaryId(raw)) ?: throw IllegalArgumentException("網に無い境界です: $raw")

    private fun zoneOrNull(raw: Long): ConflictZoneId? = if (raw < 0) null else ConflictZoneId(raw)

    private fun toBuilding(record: BuildingRecord): Building = Building(
        BuildingId(record.id),
        PlotId(record.plot),
        useOf(record.use),
        BuildingState.entries.getOrNull(record.state) ?: throw IllegalArgumentException("未知の建物の状態です: ${record.state}"),
        record.endsAtMs,
        record.residents.map { CitizenId(it) }.toSet(),
        record.capacity,
        record.vacantSinceMs,
    )

    private fun toArrival(record: ArrivalRecord): ArrivalScheduler.ArrivalState = ArrivalScheduler.ArrivalState(
        EntityId(record.entity),
        TravelPrediction(record.segmentLengthMm, record.anchorAtMs, record.traveledMicroMm, record.speedMmPerSecond),
        record.sequence,
    )

    private fun useOf(raw: Int): ZoneUse = ZoneUse.entries.getOrNull(raw) ?: throw IllegalArgumentException("未知の用途です: $raw")

    // イベントを保存用の値へ変換する（内容の種類を付ける）
    private fun toRecord(event: ScheduledEvent): EventRecord {
        val (kind, value) = when (val payload = event.payload) {
            is Long -> KIND_INTEGER to payload
            is EntityId -> KIND_ENTITY to payload.raw
            is BuildingId -> KIND_BUILDING to payload.raw
            is AbandonmentDue -> KIND_ABANDONMENT to payload.building.raw
            else -> throw IllegalArgumentException("保存できない内容のイベントがあります: ${payload::class.simpleName}")
        }
        return EventRecord(event.scheduledAtMs, event.microRound, event.phase.order, event.stableSequence, kind, value)
    }

    // 保存用の値からイベントを作り直す
    private fun toEvent(record: EventRecord): ScheduledEvent {
        val phase = EventPhase.entries.firstOrNull { it.order == record.phaseOrder }
            ?: throw IllegalArgumentException("未知の位相です: ${record.phaseOrder}")
        val payload: Any = when (record.payloadKind) {
            KIND_INTEGER -> record.payload
            KIND_ENTITY -> EntityId(record.payload)
            KIND_BUILDING -> BuildingId(record.payload)
            KIND_ABANDONMENT -> AbandonmentDue(BuildingId(record.payload))
            else -> throw IllegalArgumentException("未知の内容の種類です: ${record.payloadKind}")
        }
        return ScheduledEvent(record.scheduledAtMs, record.microRound, phase, record.stableSequence, payload)
    }

    companion object {
        // イベントの内容の種類
        const val KIND_INTEGER = 0
        const val KIND_ENTITY = 1
        const val KIND_BUILDING = 2
        const val KIND_ABANDONMENT = 3
    }
}
