package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId

/*
{
  "責務": { "TripRouteTable": "個体の経路と版を持ち、境界の閉鎖で影響を受ける個体だけを再探索する" },
  "フィールド": {
    "routes": "個体ID → 経路（非公開）",
    "closed": "閉鎖中の境界の集合（非公開）"
  },
  "処理": [
    "個体の経路を登録する",
    "境界を閉鎖し、その境界を通る個体の到達予約を取り消す",
    "影響を受けた個体の経路を閉鎖を避けて再探索する。見つからなければ経路なしとして残す"
  ],
  "副作用": { "routes": "再探索のたびに版を増やす", "closed": "閉鎖で境界を加える", "queue": "予約を取り消すことがある" },
  "エラー": { "IllegalArgumentException": "既に閉鎖済みの境界、登録されていない個体の経路の変更" },
  "補足": ["閉鎖で個体のIDは消さない", "経路なしの個体は、閉鎖の解除や別の処理で再探索される（本Phaseでは未実装）"]
}
*/
final class TripRouteTable(private val planner: RoutePlanner = RoutePlanner()) {
    // 個体ごとの経路。外部へは複製を返す
    private val routes = HashMap<EntityId, TripRoute>()
    // 閉鎖中の境界
    private val closed = HashSet<BoundaryId>()

    /*
    {
      "責務": { "assign": "個体に経路を割り当てる" },
      "処理": ["個体の経路を登録する（版はそのまま）"],
      "引数": { "id": "個体ID", "route": "割り当てる経路" },
      "副作用": { "routes": "個体の経路を置き換える" }
    }
    */
    fun assign(id: EntityId, route: TripRoute) {
        routes[id] = route
    }

    /*
    {
      "責務": { "routeOf": "個体の現在の経路を返す" },
      "処理": ["個体IDから経路を引く"],
      "引数": { "id": "個体ID" },
      "戻り値": { "route": "経路。無ければnull" }
    }
    */
    fun routeOf(id: EntityId): TripRoute? = routes[id]

    /*
    {
      "責務": { "closedBoundaries": "閉鎖中の境界の写しを返す" },
      "処理": ["閉鎖集合を複製して返す"],
      "戻り値": { "closed": "閉鎖中の境界ID集合" }
    }
    */
    fun closedBoundaries(): Set<BoundaryId> = closed.toSet()

    /*
    {
      "責務": { "close": "境界を閉鎖し、影響を受けた個体の予約を取り消して経路を作り直す" },
      "処理": [
        "境界が閉鎖済みでないか検査し、閉鎖集合へ加える",
        "その境界を経路に含む個体を探す",
        "個体の到達予約を取り消す",
        "個体の現在の区間から目的区間へ、閉鎖を避けて再探索する",
        "見つかれば版を増やして経路を更新し、見つからなければ経路なしとして残す"
      ],
      "引数": {
        "boundary": "閉鎖する境界",
        "graph": "交通グラフ（読み取りのみ）",
        "registry": "個体の正規の所在（読み取りのみ）",
        "scheduler": "到達予約の管理"
      },
      "戻り値": { "result": "再探索できた個体、経路なしの個体、予約を取り消した個体" },
      "副作用": { "closed": "境界を追加", "routes": "影響個体の経路を更新", "queue": "旧予約を取り消す" },
      "エラー": { "IllegalArgumentException": "既に閉鎖済みの境界" }
    }
    */
    fun close(
        boundary: Boundary,
        graph: TrafficGraph,
        registry: GroupRegistry,
        scheduler: ArrivalScheduler,
    ): ClosureResult {
        require(closed.add(boundary.id)) { "既に閉鎖済みの境界です: ${boundary.id.raw}" }
        // この境界を経路に含む個体だけが影響を受ける
        val affected = routes.filterValues { route ->
            route.boundaries?.any { it.id == boundary.id } == true
        }.keys.sortedBy { it.raw }
        val rerouted = HashSet<EntityId>()
        val stranded = HashSet<EntityId>()
        val cancelled = HashSet<EntityId>()
        affected.forEach { id ->
            // 旧い到達は使わない。予約が無ければ何もしない
            if (scheduler.cancel(id)) cancelled.add(id)
            if (replan(id, graph, registry) == null) stranded.add(id) else rerouted.add(id)
        }
        return ClosureResult(rerouted, stranded, cancelled)
    }

    /*
    {
      "責務": { "reopen": "閉鎖を解除し、経路が無くなっていた個体を再探索する" },
      "処理": [
        "境界が閉鎖中か調べ、閉鎖集合から外す",
        "経路なしの個体を、閉鎖を避けて再探索する",
        "見つかった個体と、まだ見つからない個体を分けて返す"
      ],
      "引数": {
        "boundary": "解除する境界",
        "graph": "交通グラフ（読み取りのみ）",
        "registry": "個体の正規の所在（読み取りのみ）"
      },
      "戻り値": { "result": "経路を取り戻した個体と、まだ経路が無い個体" },
      "副作用": { "closed": "境界を外す", "routes": "経路なしの個体の経路を更新する" },
      "エラー": { "IllegalArgumentException": "境界が閉鎖中でない" }
    }
    */
    fun reopen(boundary: BoundaryId, graph: TrafficGraph, registry: GroupRegistry): ReopenResult {
        require(closed.remove(boundary)) { "閉鎖中ではない境界です: ${boundary.raw}" }
        // 経路なしの個体だけを再探索する（経路がある個体は触らない）
        val stranded = routes.filterValues { it.boundaries == null }.keys.sortedBy { it.raw }
        val recovered = HashSet<EntityId>()
        val stillStranded = HashSet<EntityId>()
        stranded.forEach { id ->
            if (replan(id, graph, registry) == null) stillStranded.add(id) else recovered.add(id)
        }
        return ReopenResult(recovered, stillStranded)
    }

    /*
    {
      "責務": { "replan": "個体の経路を、閉鎖を避けて現在の区間から作り直す" },
      "処理": [
        "個体の現在の区間を正規状態から求める",
        "閉鎖を避けて再探索する",
        "版を一つ増やして経路を置き換える"
      ],
      "引数": {
        "id": "経路を作り直す個体ID",
        "graph": "交通グラフ（読み取りのみ）",
        "registry": "個体の正規の所在（読み取りのみ）"
      },
      "戻り値": { "route": "見つかった境界の列。見つからなければnull（経路なしとして残す）" },
      "副作用": { "routes": "個体の経路を置き換える" },
      "エラー": { "IllegalStateException": "正規状態に無い個体の経路は作り直せない" }
    }
    */
    private fun replan(id: EntityId, graph: TrafficGraph, registry: GroupRegistry): List<Boundary>? {
        val old = routes.getValue(id)
        val current = currentSegmentOf(id, registry)
        val plan = planner.plan(graph, current, old.destination, closed)
        routes[id] = TripRoute(old.destination, old.revision + 1, plan)
        return plan
    }

    /*
    {
      "責務": { "currentSegmentOf": "個体が今いる区間を正規状態から返す" },
      "処理": ["個体の移動条件を引く", "その区間IDを返す"],
      "引数": { "id": "個体ID", "registry": "個体の正規の所在（読み取りのみ）" },
      "戻り値": { "segment": "現在の区間" },
      "エラー": { "IllegalStateException": "正規状態に個体が無い" }
    }
    */
    private fun currentSegmentOf(id: EntityId, registry: GroupRegistry): SegmentId {
        val key = registry.keyOf(id) ?: throw IllegalStateException("正規状態に無い個体の経路は作り直せません: ${id.raw}")
        return SegmentId(key.segmentId)
    }
}

/*
{
  "責務": { "ReopenResult": "閉鎖の解除の結果（経路を取り戻した個体と、まだ無い個体）を表す" },
  "フィールド": {
    "recovered": "再探索で経路を取り戻した個体",
    "stillStranded": "まだ経路が無い個体"
  },
  "処理": ["値を保持する"]
}
*/
final data class ReopenResult(
    val recovered: Set<EntityId>,
    val stillStranded: Set<EntityId>,
)

/*
{
  "責務": { "ClosureResult": "境界の閉鎖の結果（個体の振り分け）を表す" },
  "フィールド": {
    "rerouted": "経路を作り直せた個体",
    "stranded": "経路が無く、待機として残した個体（IDは消さない）",
    "cancelled": "旧い到達予約を取り消した個体"
  },
  "処理": ["値を保持する"]
}
*/
final data class ClosureResult(
    val rerouted: Set<EntityId>,
    val stranded: Set<EntityId>,
    val cancelled: Set<EntityId>,
)
