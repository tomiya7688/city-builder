package com.tomiya.citybuilder.data

import com.tomiya.citybuilder.shared.EnrolledRecord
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
import com.tomiya.citybuilder.shared.ArrivalRecord
import com.tomiya.citybuilder.shared.StockRecord
import com.tomiya.citybuilder.shared.TransitRecord
import com.tomiya.citybuilder.shared.WaitRecord
import com.tomiya.citybuilder.shared.EnteredRecord
import com.tomiya.citybuilder.shared.PlacementRecord
import com.tomiya.citybuilder.shared.BuildingRecord
import com.tomiya.citybuilder.shared.CellRecord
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
import java.util.zip.CRC32

/*
{
  "責務": { "WorldSnapshotCodec": "都市の保存値をテキストの保存形式（版5）へ変換し、読み戻して形式を検査する" },
  "フィールド": {
    "FORMAT_VERSION": "この形式の版番号（6）",
    "MAGIC": "ファイル先頭の識別語"
  },
  "処理": [
    "ヘッダー・各項目の行・終端・チェックサムを書き出す",
    "チェックサム・版・識別語・各行の形式・件数を検査して読み戻す"
  ],
  "副作用": {},
  "エラー": { "IllegalArgumentException": "版が違う、行が壊れている、チェックサムが一致しない" },
  "補足": ["Processの規則は持たない（形式変換だけ）", "CRCは偶発的な破損の検知であり、改ざん対策ではない", "リストが空のときは - と書く。経路なしは ~"]
}
*/
final class WorldSnapshotCodec {

    /*
    {
      "責務": { "encode": "保存値をテキストにする" },
      "処理": ["本体の行を項目順に書く", "本体のCRC32を末尾に付ける"],
      "引数": { "snapshot": "保存する値", "worldId": "ワールドの識別子（空でない）" },
      "戻り値": { "text": "保存形式のテキスト" },
      "エラー": { "IllegalArgumentException": "worldIdが空" }
    }
    */
    fun encode(snapshot: WorldSnapshot, worldId: String): String {
        SaveHeader(FORMAT_VERSION, worldId)
        val out = StringBuilder()
        out.append("$MAGIC $FORMAT_VERSION $worldId\n")
        out.append("TICK ${snapshot.tick}\n")
        out.append("NEXT ${snapshot.nextSequence}\n")
        out.append("INSTANT ${snapshot.instantPopCount}\n")
        out.append(snapshot.lastPopped?.let { "LAST ${eventFields(it)}\n" } ?: "LAST NONE\n")
        out.append("TERRAIN ${snapshot.terrainWidth} ${snapshot.terrainHeight}\n")
        snapshot.entities.forEach { out.append("ENTITY ${entityFields(it)}\n") }
        snapshot.events.forEach { out.append("EVENT ${eventFields(it)}\n") }
        snapshot.water.forEach { out.append("WATER ${cellFields(it)}\n") }
        snapshot.roadsHorizontal.forEach { out.append("ROAD_H ${cellFields(it)}\n") }
        snapshot.roadsVertical.forEach { out.append("ROAD_V ${cellFields(it)}\n") }
        snapshot.plots.forEach { out.append("PLOT ${plotFields(it)}\n") }
        snapshot.zones.forEach { out.append("ZONE ${it.plot} ${it.use}\n") }
        snapshot.buildings.forEach { out.append("BUILDING ${buildingFields(it)}\n") }
        snapshot.usedBuildingIds.forEach { out.append("USED $it\n") }
        snapshot.arrivals.forEach { out.append("ARRIVAL ${arrivalFields(it)}\n") }
        snapshot.routes.forEach { out.append("ROUTE ${routeFields(it)}\n") }
        snapshot.closedBoundaries.forEach { out.append("CLOSED $it\n") }
        snapshot.occupancy.forEach { out.append("OCC ${it.segment} ${it.zone} ${it.count}\n") }
        snapshot.zoneFlows.forEach { out.append("FLOW ${it.zone} ${it.boundary}\n") }
        snapshot.households.forEach { out.append("HOUSEHOLD ${it.id} ${listText(it.members)}\n") }
        snapshot.workplaces.forEach { out.append("WORKPLACE ${it.citizen} ${it.building}\n") }
        snapshot.stock.forEach { out.append("STOCK ${it.building} ${it.good} ${it.amount}\n") }
        snapshot.transit.forEach { out.append("TRANSIT ${it.good} ${it.amount}\n") }
        snapshot.waiting.forEach { out.append("WAIT ${it.segment} ${it.entity} ${it.target} ${it.sinceMs} ${it.headSinceMs}\n") }
        snapshot.trafficPlacements.forEach { out.append("TPLACE ${it.entity} ${it.segment} ${it.state} ${it.revision}\n") }
        snapshot.trafficOccupancy.forEach { out.append("TOCC ${it.segment} ${it.zone} ${it.count}\n") }
        snapshot.trafficFlows.forEach { out.append("TFLOW ${it.zone} ${it.boundary}\n") }
        snapshot.trafficEntered.forEach { out.append("TENTER ${it.entity} ${it.zone}\n") }
        snapshot.enrolled.forEach { out.append("ENROLLED ${it.citizen} ${it.sinceMs} ${it.higher}\n") }
        snapshot.education.forEach { out.append("EDUCATED ${it.citizen} ${it.level}\n") }
        snapshot.growth.forEach { out.append("GROWTH ${it.building} ${it.level} ${it.streak}\n") }
        snapshot.reassignKnown.forEach { out.append("KNOWN ${it.citizen} ${it.building}\n") }
        snapshot.seeking.forEach { out.append("SEEKING ${it.citizen}\n") }
        snapshot.utilityNodes.forEach { out.append("UTIL_NODE ${it.kind} ${it.building} ${it.supply} ${it.demand}\n") }
        snapshot.utilityEdges.forEach { out.append("UTIL_EDGE ${it.kind} ${it.a} ${it.b}\n") }
        snapshot.serviceFacilities.forEach { out.append("SVC_FAC ${it.kind} ${it.building} ${it.capacity}\n") }
        snapshot.serviceDemands.forEach { out.append("SVC_DEM ${it.kind} ${it.demand}\n") }
        out.append("CLIMATE ${snapshot.climateSeason} ${snapshot.climateWeather}\n")
        out.append("VISITORS ${snapshot.portVisitors}\n")
        out.append("EXPANSION ${snapshot.expansionPeriod} ${snapshot.expansionsThisPeriod}\n")
        snapshot.resources.forEach { out.append("RESOURCE ${it.plot} ${it.kind} ${it.amount}\n") }
        snapshot.tradeRecords.forEach { out.append("TRADE ${it.isExport} ${it.good} ${it.amount}\n") }
        snapshot.districtPolicies.forEach { out.append("DIST_POL ${it.district} ${it.taxAdjustment} ${it.ecoFriendly} ${it.priorityServices}\n") }
        snapshot.districtAssignments.forEach { out.append("DIST_ASN ${it.building} ${it.district}\n") }
        snapshot.disasters.forEach { out.append("DISASTER ${it.id} ${it.kind} ${it.severity} ${it.active} ${listText(it.affected)}\n") }
        snapshot.transitLines.forEach { out.append("TLINE ${it.id} ${it.mode} ${it.capacity} ${listText(it.stops)}\n") }
        out.append("ABANDON_AFTER ${snapshot.abandonAfterMs}\n")
        out.append("TREASURY ${snapshot.treasuryBalance}\n")
        out.append("END\n")
        return out.append("CRC ${crcOf(out.toString())}\n").toString()
    }

    /*
    {
      "責務": { "decode": "テキストから保存値を読み戻し、形式と件数を検査する" },
      "処理": [
        "チェックサムを照合する",
        "ヘッダーの識別語・版を検査する",
        "各行を項目ごとに解析し、単独の項目の件数を検査する"
      ],
      "引数": { "text": "保存形式のテキスト" },
      "戻り値": { "snapshot": "読み戻した値" },
      "エラー": { "IllegalArgumentException": "CRC不一致、未知の版、行の形式不正、単独の項目の欠落や重複" }
    }
    */
    fun decode(text: String): WorldSnapshot {
        val lines = verifiedBodyLines(text)
        checkHeader(lines.first())
        val reader = LineReader(lines.drop(1))
        return reader.read()
    }

    /*
    {
      "責務": { "verifiedBodyLines": "末尾のCRCを照合し、本体の行（空行を除く）を返す" },
      "処理": ["CRCの行を探す", "本体を切り出す", "本体のCRCと一致するか照合する", "空行を除いて行に分ける"],
      "引数": { "text": "保存形式のテキスト" },
      "戻り値": { "lines": "本体の行（先頭がヘッダー）" },
      "エラー": { "IllegalArgumentException": "CRCの行が無い、またはCRCが一致しない" }
    }
    */
    private fun verifiedBodyLines(text: String): List<String> {
        val at = text.lastIndexOf("CRC ")
        require(at >= 0) { "CRCが見つかりません" }
        // CRCの行は最後の一行だけ（その後ろに余分な文字を許さない）
        val tail = text.substring(at).lines().filter { it.isNotEmpty() }
        require(tail.size == 1 && tail[0].removePrefix("CRC ").matches(Regex("[0-9]+"))) { "CRCの行が不正です" }
        val body = text.substring(0, at)
        require(tail[0].removePrefix("CRC ") == crcOf(body)) { "保存データが壊れています（CRC不一致）" }
        val lines = body.lines().filter { it.isNotEmpty() }
        require(lines.isNotEmpty()) { "保存データの本体がありません" }
        return lines
    }

    /*
    {
      "責務": { "checkHeader": "先頭行の識別語・形式版・ワールドIDを検査する" },
      "処理": ["先頭行を空白で分ける", "識別語を確かめる", "形式版を確かめる", "ワールドIDを SaveHeader で検査する"],
      "引数": { "line": "ヘッダーの行" },
      "エラー": { "IllegalArgumentException": "ヘッダーの形式、識別語、版、ワールドIDが不正" }
    }
    */
    private fun checkHeader(line: String) {
        val header = line.split(" ", limit = 3)
        require(header.size == 3 && header[0] == MAGIC) { "保存形式の識別子が違います" }
        require(header[1] == FORMAT_VERSION.toString()) { "未対応の形式版です: ${header[1]}" }
        SaveHeader(FORMAT_VERSION, header[2])
    }

    /*
    {
      "責務": { "eventFields": "イベントを空白区切りの項目にする" },
      "処理": ["順序キーと内容の種類・値を並べる"],
      "引数": { "event": "保存するイベント" },
      "戻り値": { "text": "項目の文字列" }
    }
    */
    private fun eventFields(e: EventRecord): String =
        "${e.scheduledAtMs} ${e.microRound} ${e.phaseOrder} ${e.stableSequence} ${e.payloadKind} ${e.payload}"

    private fun entityFields(e: EntityRecord): String = "${e.id} ${e.segmentId} ${e.nextBoundaryId} ${e.travelModelRevision}"

    private fun cellFields(c: CellRecord): String = "${c.x} ${c.y}"

    private fun plotFields(p: PlotRecord): String = "${p.id} ${p.x} ${p.y} ${p.width} ${p.height}"

    private fun buildingFields(b: BuildingRecord): String =
        "${b.id} ${b.plot} ${b.use} ${b.state} ${b.endsAtMs} ${b.capacity} ${listText(b.residents)} ${b.vacantSinceMs}"

    private fun arrivalFields(a: ArrivalRecord): String =
        "${a.entity} ${a.segmentLengthMm} ${a.anchorAtMs} ${a.traveledMicroMm} ${a.speedMmPerSecond} ${a.sequence}"

    private fun routeFields(r: RouteRecord): String {
        val boundaries = r.boundaries?.let { listText(it) } ?: "~"
        return "${r.entity} ${r.destination} ${r.revision} $boundaries"
    }

    // 空の列は - と書く（空白で区切る項目を一つにするため）
    private fun listText(values: List<Long>): String = if (values.isEmpty()) "-" else values.joinToString(",")

    private fun crcOf(body: String): String {
        val crc = CRC32()
        crc.update(body.toByteArray(Charsets.UTF_8))
        return crc.value.toString()
    }

    // 行の種類ごとに読み、単独の項目（TICKなど）の件数を検査する
    private final class LineReader(private val lines: List<String>) {
        private var tick: Long? = null
        private var next: Long? = null
        private var instant: Int? = null
        private var lastSeen = false
        private var last: EventRecord? = null
        private var terrain: Pair<Int, Int>? = null
        private var ended = false
        private val entities = mutableListOf<EntityRecord>()
        private val events = mutableListOf<EventRecord>()
        private val water = mutableListOf<CellRecord>()
        private val roadsH = mutableListOf<CellRecord>()
        private val roadsV = mutableListOf<CellRecord>()
        private val plots = mutableListOf<PlotRecord>()
        private val zones = mutableListOf<ZoneRecord>()
        private val buildings = mutableListOf<BuildingRecord>()
        private val used = mutableListOf<Long>()
        private val arrivals = mutableListOf<ArrivalRecord>()
        private val routes = mutableListOf<RouteRecord>()
        private val closed = mutableListOf<Long>()
        private val occupancy = mutableListOf<OccupancyRecord>()
        private val flows = mutableListOf<ZoneFlowRecord>()
        private val households = mutableListOf<HouseholdRecord>()
        private val workplaces = mutableListOf<WorkplaceRecord>()
        private val stock = mutableListOf<StockRecord>()
        private val transit = mutableListOf<TransitRecord>()
        private val waiting = mutableListOf<WaitRecord>()
        private val trafficPlacements = mutableListOf<PlacementRecord>()
        private val trafficOccupancy = mutableListOf<OccupancyRecord>()
        private val trafficFlows = mutableListOf<ZoneFlowRecord>()
        private val trafficEntered = mutableListOf<EnteredRecord>()
        private val enrolled = mutableListOf<EnrolledRecord>()
        private val education = mutableListOf<EducationRecord>()
        private val growth = mutableListOf<GrowthRecord>()
        private val reassignKnown = mutableListOf<KnownWorkerRecord>()
        private val seeking = mutableListOf<SeekingRecord>()
        private val utilityNodes = mutableListOf<UtilityNodeRecord>()
        private val utilityEdges = mutableListOf<UtilityEdgeRecord>()
        private val serviceFacilities = mutableListOf<ServiceFacilityRecord>()
        private val serviceDemands = mutableListOf<ServiceDemandRecord>()
        private var climateSeason = 0
        private var climateWeather = 0
        private var portVisitors = 0L
        // この行が無い古い保存は、増設していない状態で読む
        private var expansionPeriod = 0L
        private var expansionsThisPeriod = 0
        private val resources = mutableListOf<ResourceReserveRecord>()
        private val tradeRecords = mutableListOf<TradeRecord>()
        private val districtPolicies = mutableListOf<DistrictPolicyRecord>()
        private val districtAssignments = mutableListOf<DistrictAssignRecord>()
        private val disasters = mutableListOf<DisasterRecord>()
        private val transitLines = mutableListOf<TransitLineRecord>()
        private var abandonAfter: Long? = null
        private var treasury: Long? = null

        /*
        {
          "責務": { "read": "テキストの行を順に読み、保存の値に戻す（版・CRCと項目の重複を検査する）" },
          "処理": ["行を項目の種類で振り分ける", "終わりの行とCRCを確かめる", "保存の値に組み立てる"],
          "戻り値": { "snapshot": "読み戻した保存の値" },
          "エラー": { "IllegalArgumentException": "版違い、CRC不一致、項目の重複、形式違反" }
        }
        */
        fun read(): WorldSnapshot {
            lines.forEach { line -> readLine(line.split(" ")) }
            require(lines.isNotEmpty() && ended && lines.last() == "END") { "終端がありません" }
            require(lastSeen && tick != null && next != null && instant != null && terrain != null && abandonAfter != null && treasury != null) { "必須の項目が不足しています" }
            val (width, height) = terrain!!
            return WorldSnapshot(
                tick = tick!!,
                entities = entities,
                nextSequence = next!!,
                lastPopped = last,
                instantPopCount = instant!!,
                events = events,
                terrainWidth = width,
                terrainHeight = height,
                water = water,
                roadsHorizontal = roadsH,
                roadsVertical = roadsV,
                plots = plots,
                zones = zones,
                buildings = buildings,
                usedBuildingIds = used,
                arrivals = arrivals,
                routes = routes,
                closedBoundaries = closed,
                occupancy = occupancy,
                zoneFlows = flows,
                households = households,
                workplaces = workplaces,
                stock = stock,
                transit = transit,
                waiting = waiting,
                trafficPlacements = trafficPlacements,
                trafficOccupancy = trafficOccupancy,
                trafficFlows = trafficFlows,
                trafficEntered = trafficEntered,
                enrolled = enrolled,
                education = education,
                growth = growth,
                reassignKnown = reassignKnown,
                seeking = seeking,
                utilityNodes = utilityNodes,
                utilityEdges = utilityEdges,
                serviceFacilities = serviceFacilities,
                serviceDemands = serviceDemands,
                climateSeason = climateSeason,
                climateWeather = climateWeather,
                resources = resources,
                tradeRecords = tradeRecords,
                portVisitors = portVisitors,
                expansionPeriod = expansionPeriod,
                expansionsThisPeriod = expansionsThisPeriod,
                districtPolicies = districtPolicies,
                districtAssignments = districtAssignments,
                disasters = disasters,
                transitLines = transitLines,
                abandonAfterMs = abandonAfter!!,
                treasuryBalance = treasury!!,
            )
        }

        // 一行を項目の種類で振り分ける（項目数を確かめ、END の後の行は拒否する）
        private fun readLine(p: List<String>) {
            require(!ended) { "END の後に行があります" }
            val expected = FIELDS[p[0]]
            if (expected != null) require(p.size == expected) { "${p[0]} の項目数が違います: ${p.size}" }
            when (p[0]) {
                "TICK" -> tick = once(tick, p[1].toLong(), "TICK")
                "NEXT" -> next = once(next, p[1].toLong(), "NEXT")
                "INSTANT" -> instant = once(instant, p[1].toInt(), "INSTANT")
                "LAST" -> readLast(p)
                "TERRAIN" -> terrain = once(terrain, p[1].toInt() to p[2].toInt(), "TERRAIN")
                "END" -> ended = true
                else -> readRecord(p)
            }
        }

        private fun readLast(p: List<String>) {
            require(!lastSeen) { "LAST が重複しています" }
            require(p.size == 2 || p.size == 7) { "LAST の項目数が違います" }
            lastSeen = true
            last = if (p[1] == "NONE") null else eventOf(p.drop(1))
        }

        /*
        {
          "責務": { "readRecord": "複数の行になる項目を一行ずつ保存の値へ加える" },
          "処理": ["項目の種類に応じた行の形式を検査する", "保存の値の列へ加える"],
          "引数": { "p": "分解済みの行の項目" },
          "エラー": { "IllegalArgumentException": "項目数が違う、数値が不正、未知の行" }
        }
        */
        private fun readRecord(p: List<String>) {
            when (p[0]) {
                "ENTITY" -> entities.add(EntityRecord(p[1].toLong(), p[2].toLong(), p[3].toLong(), p[4].toLong()))
                "EVENT" -> events.add(eventOf(p.drop(1)))
                "WATER" -> water.add(CellRecord(p[1].toInt(), p[2].toInt()))
                "ROAD_H" -> roadsH.add(CellRecord(p[1].toInt(), p[2].toInt()))
                "ROAD_V" -> roadsV.add(CellRecord(p[1].toInt(), p[2].toInt()))
                "PLOT" -> plots.add(PlotRecord(p[1].toLong(), p[2].toInt(), p[3].toInt(), p[4].toInt(), p[5].toInt()))
                "ZONE" -> zones.add(ZoneRecord(p[1].toLong(), p[2].toInt()))
                "BUILDING" -> buildings.add(BuildingRecord(p[1].toLong(), p[2].toLong(), p[3].toInt(), p[4].toInt(), p[5].toLong(), p[6].toInt(), parseList(p[7]), p[8].toLong()))
                "ABANDON_AFTER" -> abandonAfter = once(abandonAfter, p[1].toLong(), "ABANDON_AFTER")
                "TREASURY" -> treasury = once(treasury, p[1].toLong(), "TREASURY")
                "USED" -> used.add(p[1].toLong())
                "ARRIVAL" -> arrivals.add(ArrivalRecord(p[1].toLong(), p[2].toLong(), p[3].toLong(), p[4].toLong(), p[5].toLong(), p[6].toLong()))
                "ROUTE" -> routes.add(RouteRecord(p[1].toLong(), p[2].toLong(), p[3].toLong(), if (p[4] == "~") null else parseList(p[4])))
                "CLOSED" -> closed.add(p[1].toLong())
                "OCC" -> occupancy.add(OccupancyRecord(p[1].toLong(), p[2].toLong(), p[3].toInt()))
                "FLOW" -> flows.add(ZoneFlowRecord(p[1].toLong(), p[2].toLong()))
                "HOUSEHOLD" -> households.add(HouseholdRecord(p[1].toLong(), parseList(p[2])))
                "WORKPLACE" -> workplaces.add(WorkplaceRecord(p[1].toLong(), p[2].toLong()))
                "STOCK" -> stock.add(StockRecord(p[1].toLong(), p[2], p[3].toLong()))
                "TRANSIT" -> transit.add(TransitRecord(p[1], p[2].toLong()))
                "TPLACE" -> trafficPlacements.add(PlacementRecord(p[1].toLong(), p[2].toLong(), p[3].toInt(), p[4].toLong()))
                "TOCC" -> trafficOccupancy.add(OccupancyRecord(p[1].toLong(), p[2].toLong(), p[3].toInt()))
                "TFLOW" -> trafficFlows.add(ZoneFlowRecord(p[1].toLong(), p[2].toLong()))
                "TENTER" -> trafficEntered.add(EnteredRecord(p[1].toLong(), p[2].toLong()))
                "ENROLLED" -> enrolled.add(EnrolledRecord(p[1].toLong(), p[2].toLong(), p[3].toInt()))
                "EDUCATED" -> education.add(EducationRecord(p[1].toLong(), p[2].toInt()))
                "GROWTH" -> growth.add(GrowthRecord(p[1].toLong(), p[2].toInt(), p[3].toInt()))
                "KNOWN" -> reassignKnown.add(KnownWorkerRecord(p[1].toLong(), p[2].toLong()))
                "SEEKING" -> seeking.add(SeekingRecord(p[1].toLong()))
                "UTIL_NODE" -> utilityNodes.add(UtilityNodeRecord(p[1].toInt(), p[2].toLong(), p[3].toLong(), p[4].toLong()))
                "UTIL_EDGE" -> utilityEdges.add(UtilityEdgeRecord(p[1].toInt(), p[2].toLong(), p[3].toLong()))
                "SVC_FAC" -> serviceFacilities.add(ServiceFacilityRecord(p[1].toInt(), p[2].toLong(), p[3].toLong()))
                "SVC_DEM" -> serviceDemands.add(ServiceDemandRecord(p[1].toInt(), p[2].toLong()))
                "CLIMATE" -> { climateSeason = p[1].toInt(); climateWeather = p[2].toInt() }
                "VISITORS" -> portVisitors = p[1].toLong()
                "EXPANSION" -> { expansionPeriod = p[1].toLong(); expansionsThisPeriod = p[2].toInt() }
                "RESOURCE" -> resources.add(ResourceReserveRecord(p[1].toLong(), p[2].toInt(), p[3].toLong()))
                "TRADE" -> tradeRecords.add(TradeRecord(p[1].toInt(), p[2], p[3].toLong()))
                "DIST_POL" -> districtPolicies.add(DistrictPolicyRecord(p[1].toLong(), p[2].toInt(), p[3].toInt(), p[4].toInt()))
                "DIST_ASN" -> districtAssignments.add(DistrictAssignRecord(p[1].toLong(), p[2].toLong()))
                "DISASTER" -> disasters.add(DisasterRecord(p[1].toLong(), p[2].toInt(), p[3].toInt(), p[4].toInt(), parseList(p[5])))
                "TLINE" -> transitLines.add(TransitLineRecord(p[1].toLong(), p[2].toInt(), p[3].toInt(), parseList(p[4])))
                "WAIT" -> waiting.add(WaitRecord(p[1].toLong(), p[2].toLong(), p[3].toLong(), p[4].toLong(), p[5].toLong()))
                else -> throw IllegalArgumentException("未知の行です: ${p[0]}")
            }
        }

        private fun eventOf(p: List<String>): EventRecord {
            require(p.size == 6) { "イベントの項目数が違います" }
            return EventRecord(p[0].toLong(), p[1].toInt(), p[2].toInt(), p[3].toLong(), p[4].toInt(), p[5].toLong())
        }

        // 単独の項目が二度現れたら形式違反にする
        private fun <T : Any> once(current: T?, value: T, name: String): T {
            require(current == null) { "$name が重複しています" }
            return value
        }
    }

    companion object {
        // この形式の版番号。形式を変えたら上げる
        const val FORMAT_VERSION = 10
        // ファイル先頭の識別語
        const val MAGIC = "CBSAVE"

        // 行の種類ごとの項目数（識別子を含む）。LAST と EVENT は別に確かめる
        private val FIELDS = mapOf(
            "TICK" to 2, "NEXT" to 2, "INSTANT" to 2, "TERRAIN" to 3, "ENTITY" to 5, "WATER" to 3,
            "ROAD_H" to 3, "ROAD_V" to 3, "PLOT" to 6, "ZONE" to 3, "BUILDING" to 9, "ABANDON_AFTER" to 2, "TREASURY" to 2, "USED" to 2,
            "ARRIVAL" to 7, "ROUTE" to 5, "CLOSED" to 2, "OCC" to 4, "FLOW" to 3, "HOUSEHOLD" to 3, "WORKPLACE" to 3, "STOCK" to 4, "TRANSIT" to 3, "WAIT" to 6, "TPLACE" to 5, "TOCC" to 4, "TFLOW" to 3, "TENTER" to 3, "ENROLLED" to 4, "EDUCATED" to 3, "GROWTH" to 4, "KNOWN" to 3, "SEEKING" to 2, "UTIL_NODE" to 5, "UTIL_EDGE" to 4, "SVC_FAC" to 4, "SVC_DEM" to 3, "CLIMATE" to 3, "VISITORS" to 2, "RESOURCE" to 4, "TRADE" to 4, "DIST_POL" to 5, "DIST_ASN" to 3, "DISASTER" to 6, "TLINE" to 5, "END" to 1,
        )

        /*
        {
          "責務": { "parseList": "- または ,区切りの番号の列を読む" },
          "処理": ["- は空の列とみなす", "それ以外は , で分けて数にする"],
          "引数": { "text": "列の文字列" },
          "戻り値": { "values": "数の列" }
        }
        */
        private fun parseList(text: String): List<Long> = if (text == "-") emptyList() else text.split(",").map { it.toLong() }
    }
}
