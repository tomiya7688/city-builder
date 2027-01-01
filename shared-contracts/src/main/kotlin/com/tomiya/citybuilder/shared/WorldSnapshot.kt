package com.tomiya.citybuilder.shared

/*
{
  "責務": { "WorldSnapshot": "セーブ境界での都市の正規状態を、Dataが書式変換できる値として表す（処理のルールは持たない）" },
  "フィールド": {
    "tick": "論理時刻（ミリ秒）",
    "entities": "全個体の移動条件（ID昇順）",
    "nextSequence": "イベントキューが次に採番する安定順序番号",
    "lastPopped": "直前に取り出したイベント（無ければnull）",
    "instantPopCount": "直前の時刻に取り出した件数",
    "events": "未取出しのイベント（順序どおり）",
    "terrainWidth": "マップの東西のセル数",
    "terrainHeight": "マップの南北のセル数",
    "water": "水域のセル",
    "roadsHorizontal": "東西向きの道路のセル",
    "roadsVertical": "南北向きの道路のセル",
    "plots": "敷地（ID・左下・幅・高さ）",
    "zones": "敷地の用途（敷地ID・用途の番号）",
    "buildings": "建物の状態（住民を含む）",
    "usedBuildingIds": "一度でも使われた建物ID（再利用を防ぐ）",
    "arrivals": "到達予約（個体ごとの区間・進捗・速度・予約の順序番号）",
    "routes": "個体の経路（行き先・版・境界の列、無ければnull）",
    "closedBoundaries": "閉鎖中の境界",
    "occupancy": "区間と競合領域の組ごとの占有数",
    "zoneFlows": "競合領域を占有している流れ（境界）",
    "households": "世帯（ID と住民の一覧）",
    "workplaces": "住民の勤務先（住民ID と建物ID の組）",
    "stock": "建物ごとの商品の在庫（建物ID・商品名・数量）",
    "transit": "商品ごとの輸送中の数（商品名・数量）",
    "abandonAfterMs": "空室から放棄までの時間（都市の設定）",
    "treasuryBalance": "都市の資金の残高"
  },
  "処理": ["値を保持する"],
  "補足": ["数値の範囲や整合の検査は、Processが復元するときに行う", "用途・状態は Process の列挙の順番号で表す"]
}
*/
final data class WorldSnapshot(
    val tick: Long,
    val entities: List<EntityRecord>,
    val nextSequence: Long,
    val lastPopped: EventRecord?,
    val instantPopCount: Int,
    val events: List<EventRecord>,
    val terrainWidth: Int,
    val terrainHeight: Int,
    val water: List<CellRecord>,
    val roadsHorizontal: List<CellRecord>,
    val roadsVertical: List<CellRecord>,
    val plots: List<PlotRecord>,
    val zones: List<ZoneRecord>,
    val buildings: List<BuildingRecord>,
    val usedBuildingIds: List<Long>,
    val arrivals: List<ArrivalRecord>,
    val routes: List<RouteRecord>,
    val closedBoundaries: List<Long>,
    val occupancy: List<OccupancyRecord>,
    val zoneFlows: List<ZoneFlowRecord>,
    val households: List<HouseholdRecord>,
    val workplaces: List<WorkplaceRecord>,
    val stock: List<StockRecord>,
    val transit: List<TransitRecord>,
    val abandonAfterMs: Long,
    val treasuryBalance: Long,
    val waiting: List<WaitRecord> = emptyList(),
    val trafficPlacements: List<PlacementRecord> = emptyList(),
    val trafficOccupancy: List<OccupancyRecord> = emptyList(),
    val trafficFlows: List<ZoneFlowRecord> = emptyList(),
    val trafficEntered: List<EnteredRecord> = emptyList(),
    val enrolled: List<EnrolledRecord> = emptyList(),
    val education: List<EducationRecord> = emptyList(),
    val growth: List<GrowthRecord> = emptyList(),
    val reassignKnown: List<KnownWorkerRecord> = emptyList(),
    val seeking: List<SeekingRecord> = emptyList(),
    val utilityNodes: List<UtilityNodeRecord> = emptyList(),
    val utilityEdges: List<UtilityEdgeRecord> = emptyList(),
    val serviceFacilities: List<ServiceFacilityRecord> = emptyList(),
    val serviceDemands: List<ServiceDemandRecord> = emptyList(),
    val climateSeason: Int = 0,
    val climateWeather: Int = 0,
    val resources: List<ResourceReserveRecord> = emptyList(),
    val tradeRecords: List<TradeRecord> = emptyList(),
    val portVisitors: Long = 0L,
    val districtPolicies: List<DistrictPolicyRecord> = emptyList(),
    val districtAssignments: List<DistrictAssignRecord> = emptyList(),
    val disasters: List<DisasterRecord> = emptyList(),
    val transitLines: List<TransitLineRecord> = emptyList(),
    // 増設の回数を数えている期の番号と、その期の増設数
    val expansionPeriod: Long = 0L,
    val expansionsThisPeriod: Int = 0,
)

/*
{
  "責務": { "EntityRecord": "個体一つの移動条件を保存用に表す" },
  "フィールド": { "id": "個体ID", "segmentId": "所属区間", "nextBoundaryId": "次の境界", "travelModelRevision": "移動規則の版" }
}
*/
final data class EntityRecord(
    val id: Long,
    val segmentId: Long,
    val nextBoundaryId: Long,
    val travelModelRevision: Long,
)

/*
{
  "責務": { "EventRecord": "一つのイベントの順序キーと内容を保存用に表す" },
  "フィールド": {
    "scheduledAtMs": "処理時刻",
    "microRound": "同一時刻内のラウンド",
    "phaseOrder": "位相の順序値",
    "stableSequence": "安定順序番号",
    "payloadKind": "内容の種類（0: 整数、1: 個体ID、2: 建物ID）",
    "payload": "内容の値"
  }
}
*/
final data class EventRecord(
    val scheduledAtMs: Long,
    val microRound: Int,
    val phaseOrder: Int,
    val stableSequence: Long,
    val payloadKind: Int,
    val payload: Long,
)

/*
{
  "責務": { "CellRecord": "マップのセル一つを表す" },
  "フィールド": { "x": "東西の位置", "y": "南北の位置" }
}
*/
final data class CellRecord(val x: Int, val y: Int)

/*
{
  "責務": { "PlotRecord": "敷地一つの矩形を表す" },
  "フィールド": { "id": "敷地ID", "x": "左下の東西位置", "y": "左下の南北位置", "width": "幅", "height": "高さ" }
}
*/
final data class PlotRecord(val id: Long, val x: Int, val y: Int, val width: Int, val height: Int)

/*
{
  "責務": { "ZoneRecord": "敷地の用途を表す" },
  "フィールド": { "plot": "敷地ID", "use": "用途の番号（Processの用途の順序）" }
}
*/
final data class ZoneRecord(val plot: Long, val use: Int)

/*
{
  "責務": { "BuildingRecord": "建物一つの状態を表す" },
  "フィールド": {
    "id": "建物ID",
    "plot": "敷地ID",
    "use": "用途の番号",
    "state": "状態の番号（Processの状態の順序）",
    "endsAtMs": "完成予定時刻",
    "capacity": "定員",
    "residents": "住民IDの一覧"
  }
}
*/
final data class BuildingRecord(
    val id: Long,
    val plot: Long,
    val use: Int,
    val state: Int,
    val endsAtMs: Long,
    val capacity: Int,
    val residents: List<Long>,
    val vacantSinceMs: Long,
)

/*
{
  "責務": { "ArrivalRecord": "個体の到達予約（進捗は切り捨てずマイクロメートルで）を表す" },
  "フィールド": {
    "entity": "個体ID",
    "segmentLengthMm": "区間長",
    "anchorAtMs": "基準時刻",
    "traveledMicroMm": "基準時刻の進捗（マイクロメートル）",
    "speedMmPerSecond": "速度",
    "sequence": "この予約に対応するイベントの安定順序番号"
  }
}
*/
final data class ArrivalRecord(
    val entity: Long,
    val segmentLengthMm: Long,
    val anchorAtMs: Long,
    val traveledMicroMm: Long,
    val speedMmPerSecond: Long,
    val sequence: Long,
)

/*
{
  "責務": { "RouteRecord": "個体の経路を表す（境界は番号の列）" },
  "フィールド": {
    "entity": "個体ID",
    "destination": "目的区間",
    "revision": "経路の版",
    "boundaries": "境界の番号の列（経路なしは null）"
  }
}
*/
final data class RouteRecord(
    val entity: Long,
    val destination: Long,
    val revision: Long,
    val boundaries: List<Long>?,
)

/*
{
  "責務": { "OccupancyRecord": "区間と競合領域の組の占有数を表す" },
  "フィールド": { "segment": "区間", "zone": "競合領域（無ければ -1）", "count": "占有数" }
}
*/
final data class OccupancyRecord(val segment: Long, val zone: Long, val count: Int)

/*
{
  "責務": { "ZoneFlowRecord": "競合領域を占有している流れ（境界）を表す" },
  "フィールド": { "zone": "競合領域", "boundary": "進入した境界" }
}
*/
final data class ZoneFlowRecord(val zone: Long, val boundary: Long)

/*
{
  "責務": { "HouseholdRecord": "世帯一つの住民の一覧を表す" },
  "フィールド": { "id": "世帯ID", "members": "住民IDの一覧" }
}
*/
final data class HouseholdRecord(val id: Long, val members: List<Long>)

/*
{
  "責務": { "WorkplaceRecord": "住民一人の勤務先を表す" },
  "フィールド": { "citizen": "住民ID", "building": "勤務先の建物ID" }
}
*/
final data class WorkplaceRecord(val citizen: Long, val building: Long)

/*
{
  "責務": { "StockRecord": "建物一つの商品の在庫を表す" },
  "フィールド": { "building": "建物ID", "good": "商品の名前（GoodCategory の名前）", "amount": "在庫の数" }
}
*/
final data class StockRecord(val building: Long, val good: String, val amount: Long)

/*
{
  "責務": { "TransitRecord": "商品一つの輸送中の数を表す" },
  "フィールド": { "good": "商品の名前（GoodCategory の名前）", "amount": "輸送中の数" }
}
*/
final data class TransitRecord(val good: String, val amount: Long)

/*
{
  "責務": { "WaitRecord": "待機列の一人分を保存用に表す" },
  "フィールド": {
    "segment": "待つ列の区間ID",
    "entity": "待つ個体ID",
    "target": "待ち先の区間ID",
    "sinceMs": "待ち始めた論理時刻",
    "headSinceMs": "列の先頭が最後に進んだ論理時刻"
  }
}
*/
final data class WaitRecord(val segment: Long, val entity: Long, val target: Long, val sinceMs: Long, val headSinceMs: Long)

/*
{
  "責務": { "PlacementRecord": "交通の世界の個体の所属を保存用に表す" },
  "フィールド": { "entity": "個体ID", "segment": "所属区間", "state": "移動の状態（MoveStateの序数）", "revision": "所属の版" }
}
*/
final data class PlacementRecord(val entity: Long, val segment: Long, val state: Int, val revision: Long)

/*
{
  "責務": { "EnteredRecord": "個体が今の区間に入った時の競合領域を保存用に表す" },
  "フィールド": { "entity": "個体ID", "zone": "競合領域（無ければ-1）" }
}
*/
final data class EnteredRecord(val entity: Long, val zone: Long)

/*
{
  "責務": { "EnrolledRecord": "在学中の住民を保存用に表す（版8）" },
  "フィールド": {
    "citizen": "住民ID",
    "sinceMs": "在学に入った時刻（ミリ秒）",
    "higher": "高等教育まで行くか（1: はい、0: 基礎まで）"
  }
}
*/
final data class EnrolledRecord(val citizen: Long, val sinceMs: Long, val higher: Int)

/*
{
  "責務": { "EducationRecord": "卒業した住民の教育の段階を保存用に表す（版7）" },
  "フィールド": {
    "citizen": "住民ID",
    "level": "教育の段階の序数（0: 未就学、1: 基礎、2: 高等）"
  }
}
*/
final data class EducationRecord(val citizen: Long, val level: Int)

/*
{
  "責務": { "GrowthRecord": "建物の成長（レベルと条件の回数）を保存用に表す（版9）" },
  "フィールド": {
    "building": "建物ID",
    "level": "レベル（1 以上）",
    "streak": "条件が続けて満たされた回数（0 以上）"
  }
}
*/
final data class GrowthRecord(val building: Long, val level: Int, val streak: Int)

/*
{
  "責務": { "KnownWorkerRecord": "再配属の前回の同期時点の勤務者を保存の一行にする（失職の差分の基準）" },
  "フィールド": {
    "citizen": "住民ID",
    "building": "前回の同期時点の勤務先の建物ID"
  },
  "補足": ["保存の行は住民IDの昇順"]
}
*/
final data class KnownWorkerRecord(val citizen: Long, val building: Long)

/*
{
  "責務": { "SeekingRecord": "勤務先を失い求職中の住民を保存の一行にする" },
  "フィールド": { "citizen": "住民ID" },
  "補足": ["保存の行は住民IDの昇順"]
}
*/
final data class SeekingRecord(val citizen: Long)

/*
{
  "責務": { "UtilityNodeRecord": "インフラ接続網のノード（供給量と需要量）を保存用に表す" },
  "フィールド": {
    "kind": "インフラ種類の序数（0: 電力、1: 上水、2: 下水）",
    "building": "建物ID",
    "supply": "供給量（0以上）",
    "demand": "需要量（0以上）"
  }
}
*/
final data class UtilityNodeRecord(val kind: Int, val building: Long, val supply: Long, val demand: Long)

/*
{
  "責務": { "UtilityEdgeRecord": "インフラ接続網の無向辺を保存用に表す" },
  "フィールド": {
    "kind": "インフラ種類の序数（0: 電力、1: 上水、2: 下水）",
    "a": "一方の建物ID（bより小さい）",
    "b": "もう一方の建物ID"
  }
}
*/
final data class UtilityEdgeRecord(val kind: Int, val a: Long, val b: Long)

/*
{
  "責務": { "ServiceFacilityRecord": "公共サービス施設の処理能力を保存用に表す" }
}
*/
final data class ServiceFacilityRecord(val kind: Int, val building: Long, val capacity: Long)

/*
{
  "責務": { "ServiceDemandRecord": "公共サービス種別ごとの総需要を保存用に表す" }
}
*/
final data class ServiceDemandRecord(val kind: Int, val demand: Long)

/*
{
  "責務": { "ResourceReserveRecord": "敷地の資源残量を保存用に表す" }
}
*/
final data class ResourceReserveRecord(val plot: Long, val kind: Int, val amount: Long)

/*
{
  "責務": { "TradeRecord": "域外貿易の輸出入記録を保存用に表す" }
}
*/
final data class TradeRecord(val isExport: Int, val good: String, val amount: Long)

/*
{
  "責務": { "DistrictPolicyRecord": "地区政策を保存用に表す" }
}
*/
final data class DistrictPolicyRecord(val district: Long, val taxAdjustment: Int, val ecoFriendly: Int, val priorityServices: Int)

/*
{
  "責務": { "DistrictAssignRecord": "建物の地区割当を保存用に表す" }
}
*/
final data class DistrictAssignRecord(val building: Long, val district: Long)

/*
{
  "責務": { "DisasterRecord": "災害記録を保存用に表す" }
}
*/
final data class DisasterRecord(val id: Long, val kind: Int, val severity: Int, val active: Int, val affected: List<Long>)

/*
{
  "責務": { "TransitLineRecord": "公共交通路線を保存用に表す" }
}
*/
final data class TransitLineRecord(val id: Long, val mode: Int, val capacity: Int, val stops: List<Long>)
