package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId

/*
{
  "責務": { "TripRouteTable": "個体の経路と版を持ち、境界の閉鎖・解除で影響を受ける個体の経路を作り直す" },
  "フィールド": {
    "routes": "個体ID → 経路（非公開）",
    "closed": "閉鎖中の境界の集合（非公開）",
    "planner": "閉鎖を避けた経路を求める（参照のみ）"
  },
  "処理": [
    "個体の経路を登録する",
    "境界を閉鎖し、その境界を通る個体の経路を閉鎖を避けて作り直す。見つからなければ経路なしとして残す",
    "境界の解除で、経路なしの個体を再探索する",
    "個体の次の境界を、経路から返す"
  ],
  "副作用": { "routes": "作り直しのたびに版を増やす", "closed": "閉鎖・解除で境界を加える・外す" },
  "エラー": {
    "IllegalArgumentException": "既に閉鎖済みの境界、閉鎖中でない境界の解除",
    "IllegalStateException": "正規状態に無い個体の経路は作り直せない（何も変えない）"
  },
  "補足": [
    "到達予約は取り消さない。予約は『現在の区間の終端に着く』時刻であり、着いた時点で次の境界を経路から決める",
    "閉鎖の判定は全個体の作り直しの計算を先に終えてから、状態を書き換える（途中失敗で半端にならない）"
  ]
}
*/
final class TripRouteTable(private val planner: RoutePlanner = RoutePlanner()) {
    // 個体ごとの経路
    private val routes = HashMap<EntityId, TripRoute>()
    // 閉鎖中の境界
    private val closed = HashSet<BoundaryId>()

    /*
    {
      "責務": { "assign": "個体に経路を割り当てる" },
      "処理": ["個体の経路を登録する（経路の値は複製されているので、呼び出し側が変えても影響しない）"],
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
      "責務": { "nextBoundary": "個体が次に進む境界を経路から返す（経路なし・到着済みならnull）" },
      "処理": ["経路の先頭の境界を返す"],
      "引数": { "id": "個体ID" },
      "戻り値": { "boundary": "次の境界。無ければnull" }
    }
    */
    fun nextBoundary(id: EntityId): Boundary? = routes[id]?.boundaries?.firstOrNull()

    /*
    {
      "責務": { "passBoundary": "個体が次の境界を通過したとき、その境界を経路から外す" },
      "処理": ["経路の先頭が指定の境界か確かめる", "先頭を外した経路で置き換える（版は変えない）"],
      "引数": { "id": "個体ID", "boundary": "通過した境界" },
      "副作用": { "routes": "経路の先頭を外す" },
      "エラー": { "IllegalArgumentException": "経路なし、または先頭が通過した境界と一致しない" }
    }
    */
    fun passBoundary(id: EntityId, boundary: Boundary) {
        val route = routes[id] ?: throw IllegalArgumentException("経路のない個体です: ${id.raw}")
        val rest = route.boundaries ?: throw IllegalArgumentException("経路なしの個体は境界を通過できません: ${id.raw}")
        require(rest.firstOrNull()?.id == boundary.id) { "経路の先頭と通過した境界が一致しません" }
        routes[id] = TripRoute(route.destination, route.revision, rest.drop(1))
    }

    /*
    {
      "責務": { "exportRoutes": "個体の経路の写しを返す（保存用）" },
      "処理": ["経路の表を複製して返す"],
      "戻り値": { "routes": "個体ID → 経路" }
    }
    */
    fun exportRoutes(): Map<EntityId, TripRoute> = routes.toMap()

    /*
    {
      "責務": { "restoreState": "保存された経路と閉鎖を、空の状態へ戻す" },
      "処理": ["状態が空であることを確かめる", "経路と閉鎖を登録する"],
      "引数": { "routes": "個体ID → 経路", "closedBoundaries": "閉鎖中の境界" },
      "副作用": { "routes": "経路を登録する", "closed": "閉鎖を登録する" },
      "エラー": { "IllegalArgumentException": "状態が空でない" }
    }
    */
    fun restoreState(routeMap: Map<EntityId, TripRoute>, closedBoundaries: Set<BoundaryId>) {
        require(routes.isEmpty() && closed.isEmpty()) { "経路の状態が空ではありません" }
        routes.putAll(routeMap)
        closed.addAll(closedBoundaries)
    }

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
      "責務": { "close": "境界を閉鎖し、その境界を通る個体の経路を作り直す" },
      "処理": [
        "境界が閉鎖中でないか調べる",
        "影響を受ける個体の現在の区間を正規状態から求める（すべて揃うまで何も変えない）",
        "閉鎖を避けて全員の新しい経路を計算する",
        "閉鎖集合と経路を書き換える"
      ],
      "引数": {
        "boundary": "閉鎖する境界",
        "graph": "交通グラフ（読み取りのみ）",
        "registry": "個体の正規の所在（読み取りのみ）"
      },
      "戻り値": { "result": "経路を作り直せた個体と、経路なしになった個体" },
      "副作用": { "closed": "境界を追加", "routes": "影響個体の経路を更新" },
      "エラー": { "IllegalArgumentException": "既に閉鎖済みの境界", "IllegalStateException": "正規状態に無い個体がいる（何も変えない）" }
    }
    */
    fun close(boundary: Boundary, graph: TrafficGraph, registry: GroupRegistry): ClosureResult {
        require(boundary.id !in closed) { "既に閉鎖済みの境界です: ${boundary.id.raw}" }
        val affected = routes.filterValues { route -> route.boundaries?.any { it.id == boundary.id } == true }.keys.sortedBy { it.raw }
        val nextClosed = closed + boundary.id
        // 先に全員分の計算を終える（途中で失敗しても状態は変わらない）
        val plans = affected.associateWith { id -> planFor(id, graph, registry, nextClosed) }
        closed.add(boundary.id)
        plans.forEach { (id, plan) -> replaceRoute(id, plan) }
        val rerouted = plans.filterValues { it != null }.keys
        val stranded = plans.filterValues { it == null }.keys
        return ClosureResult(rerouted, stranded)
    }

    /*
    {
      "責務": { "reopen": "閉鎖を解除し、経路なしの個体を再探索する" },
      "処理": [
        "境界が閉鎖中か調べ、閉鎖集合から外す",
        "経路なしの個体を、閉鎖を避けて再探索する（計算を先に終える）",
        "見つかった個体と、まだ見つからない個体を分けて返す"
      ],
      "引数": {
        "boundary": "解除する境界",
        "graph": "交通グラフ（読み取りのみ）",
        "registry": "個体の正規の所在（読み取りのみ）"
      },
      "戻り値": { "result": "経路を取り戻した個体と、まだ経路が無い個体" },
      "副作用": { "closed": "境界を外す", "routes": "経路なしの個体の経路を更新する" },
      "エラー": { "IllegalArgumentException": "境界が閉鎖中でない", "IllegalStateException": "正規状態に無い個体がいる（何も変えない）" }
    }
    */
    fun reopen(boundary: BoundaryId, graph: TrafficGraph, registry: GroupRegistry): ReopenResult {
        require(boundary in closed) { "閉鎖中ではない境界です: ${boundary.raw}" }
        val nextClosed = closed - boundary
        val stranded = routes.filterValues { it.boundaries == null }.keys.sortedBy { it.raw }
        val plans = stranded.associateWith { id -> planFor(id, graph, registry, nextClosed) }
        closed.remove(boundary)
        plans.forEach { (id, plan) -> replaceRoute(id, plan) }
        return ReopenResult(plans.filterValues { it != null }.keys, plans.filterValues { it == null }.keys)
    }

    /*
    {
      "責務": { "planFor": "個体の現在の区間から目的区間までの経路を、閉鎖集合を避けて求める（状態は変えない）" },
      "処理": ["個体の現在の区間を正規状態から求める", "閉鎖を避けて経路を探す"],
      "引数": {
        "id": "個体ID",
        "graph": "交通グラフ",
        "registry": "個体の正規の所在",
        "blocked": "その時点の閉鎖集合"
      },
      "戻り値": { "plan": "見つかった境界の列。見つからなければnull" },
      "エラー": { "IllegalStateException": "正規状態に個体が無い" }
    }
    */
    private fun planFor(id: EntityId, graph: TrafficGraph, registry: GroupRegistry, blocked: Set<BoundaryId>): List<Boundary>? {
        val destination = routes.getValue(id).destination
        val key = registry.keyOf(id) ?: throw IllegalStateException("正規状態に無い個体の経路は作り直せません: ${id.raw}")
        return planner.plan(graph, SegmentId(key.segmentId), destination, blocked)
    }

    /*
    {
      "責務": { "replaceRoute": "個体の経路を、計算済みの結果で置き換える（版を一つ増やす）" },
      "処理": ["旧い経路の版を取り出す", "版を一つ増やした新しい経路で置き換える"],
      "引数": { "id": "個体ID", "plan": "計算済みの境界の列（なければ経路なし）" },
      "副作用": { "routes": "個体の経路を置き換える" }
    }
    */
    private fun replaceRoute(id: EntityId, plan: List<Boundary>?) {
        val old = routes.getValue(id)
        routes[id] = TripRoute(old.destination, old.revision + 1, plan)
    }
}

/*
{
  "責務": { "ClosureResult": "境界の閉鎖の結果（経路を作り直せた個体と、経路なしの個体）を表す" },
  "フィールド": {
    "rerouted": "閉鎖を避けた経路を得た個体",
    "stranded": "経路が無く、IDを残して待機する個体"
  },
  "処理": ["値を保持する"]
}
*/
final data class ClosureResult(
    val rerouted: Set<EntityId>,
    val stranded: Set<EntityId>,
)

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
