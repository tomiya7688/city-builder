package com.tomiya.citybuilder.process

import java.util.ArrayDeque

/*
{
  "責務": { "UtilityComponentStatus": "インフラ接続成分ごとの供給・需要・不足と供給状態を保持する" },
  "フィールド": {
    "nodes": "接続成分に含まれる建物ID集合（昇順）",
    "totalSupply": "成分内の総供給量（0以上）",
    "totalDemand": "成分内の総需要量（0以上）",
    "deficit": "不足量（需要 - 供給、0未満は0）",
    "level": "供給状態（AVAILABLE / LIMITED / UNAVAILABLE）"
  },
  "補足": ["読み取り専用の値オブジェクト"]
}
*/
final data class UtilityComponentStatus(
    val nodes: List<BuildingId>,
    val totalSupply: Long,
    val totalDemand: Long,
    val deficit: Long,
    val level: UtilityLevel,
)

/*
{
  "責務": { "UtilityNodeSnapshot": "保存用に単一ノードの供給量と需要量を保持する" },
  "フィールド": {
    "building": "建物ID",
    "supply": "供給量（0以上）",
    "demand": "需要量（0以上）"
  }
}
*/
final data class UtilityNodeSnapshot(
    val building: BuildingId,
    val supply: Long,
    val demand: Long,
)

/*
{
  "責務": { "UtilityNetwork": "単一種類の都市インフラ（電力・上水・下水）の接続網と成分ごとの需給を管理する" },
  "フィールド": {
    "kind": "インフラの種類（電力・上水・下水）",
    "supplyByNode": "ノードごとの供給量（非公開）",
    "demandByNode": "ノードごとの需要量（非公開）",
    "adjacency": "無向グラフの隣接集合（非公開）"
  },
  "処理": [
    "供給量・需要量・接続辺を更新する",
    "接続成分ごとに総供給と総需要を集計し、供給状態と不足量を判定する",
    "別系統（異なるUtilityKind）には一切影響しない"
  ],
  "副作用": {
    "supplyByNode": "供給量の登録・解除で更新される",
    "demandByNode": "需要量の登録・解除で更新される",
    "adjacency": "接続・切断・ノード削除で更新される"
  },
  "エラー": { "IllegalArgumentException": "供給量または需要量が負の値、または自己ループの接続" },
  "補足": ["接続されていない建物へ自動で供給しない"]
}
*/
final class UtilityNetwork(
    val kind: UtilityKind,
) {
    private val supplyByNode = HashMap<BuildingId, Long>()
    private val demandByNode = HashMap<BuildingId, Long>()
    private val adjacency = HashMap<BuildingId, MutableSet<BuildingId>>()

    /*
    {
      "責務": { "setSupply": "指定した建物の供給量を設定する" },
      "引数": {
        "id": "対象の建物ID",
        "capacity": "供給量（0以上）"
      },
      "副作用": { "supplyByNode": "供給量を保存し、ノードを網に登録する" },
      "エラー": { "IllegalArgumentException": "capacityが負の値" }
    }
    */
    fun setSupply(id: BuildingId, capacity: Long) {
        require(capacity >= 0L) { "供給量は 0 以上である必要があります: $capacity" }
        ensureNode(id)
        supplyByNode[id] = capacity
    }

    /*
    {
      "責務": { "setDemand": "指定した建物の需要量を設定する" },
      "引数": {
        "id": "対象の建物ID",
        "demand": "需要量（0以上）"
      },
      "副作用": { "demandByNode": "需要量を保存し、ノードを網に登録する" },
      "エラー": { "IllegalArgumentException": "demandが負の値" }
    }
    */
    fun setDemand(id: BuildingId, demand: Long) {
        require(demand >= 0L) { "需要量は 0 以上である必要があります: $demand" }
        ensureNode(id)
        demandByNode[id] = demand
    }

    /*
    {
      "責務": { "connect": "2つの建物を無向辺で接続する" },
      "引数": {
        "a": "一方の建物ID",
        "b": "もう一方の建物ID"
      },
      "副作用": { "adjacency": "双方の隣接集合に相手を追加する" },
      "エラー": { "IllegalArgumentException": "同一の建物IDを指定した場合" }
    }
    */
    fun connect(a: BuildingId, b: BuildingId) {
        require(a != b) { "同じ建物同士は接続できません: ${a.raw}" }
        ensureNode(a).add(b)
        ensureNode(b).add(a)
    }

    /*
    {
      "責務": { "disconnect": "2つの建物の間の接続を外す" },
      "引数": {
        "a": "一方の建物ID",
        "b": "もう一方の建物ID"
      },
      "副作用": { "adjacency": "双方の隣接集合から相手を削除する" }
    }
    */
    fun disconnect(a: BuildingId, b: BuildingId) {
        adjacency[a]?.remove(b)
        adjacency[b]?.remove(a)
    }

    /*
    {
      "責務": { "removeNode": "建物を網から外し、供給・需要・接続辺をすべて消去する" },
      "引数": { "id": "削除する建物ID" },
      "副作用": {
        "supplyByNode": "対象の供給量を削除する",
        "demandByNode": "対象の需要量を削除する",
        "adjacency": "対象と隣接辺を削除する"
      }
    }
    */
    fun removeNode(id: BuildingId) {
        supplyByNode.remove(id)
        demandByNode.remove(id)
        val neighbors = adjacency.remove(id) ?: return
        for (neighbor in neighbors) {
            adjacency[neighbor]?.remove(id)
        }
    }

    /*
    {
      "責務": { "statusOf": "指定した建物が属する接続成分の供給状態を返す" },
      "引数": { "id": "照会する建物ID" },
      "戻り値": { "UtilityComponentStatus": "成分の需給と供給状態。未登録ノードなら需要0・供給0・UNAVAILABLE" }
    }
    */
    fun statusOf(id: BuildingId): UtilityComponentStatus {
        if (id !in adjacency) {
            return UtilityComponentStatus(listOf(id), 0L, 0L, 0L, UtilityLevel.UNAVAILABLE)
        }
        val nodes = collectComponent(id)
        return buildStatus(nodes)
    }

    /*
    {
      "責務": { "components": "すべての接続成分の供給状態を決定的な順序で返す" },
      "戻り値": { "List<UtilityComponentStatus>": "先頭ノードIDの昇順に並んだ成分状態一覧" }
    }
    */
    fun components(): List<UtilityComponentStatus> {
        val visited = HashSet<BuildingId>()
        val result = ArrayList<UtilityComponentStatus>()
        val sortedIds = adjacency.keys.sortedBy { it.raw }
        for (id in sortedIds) {
            if (id in visited) continue
            val nodes = collectComponent(id)
            visited.addAll(nodes)
            result.add(buildStatus(nodes))
        }
        return result
    }

    /*
    {
      "責務": { "evaluateTransition": "指定したノード集合について、変更前後の供給レベルを比較して変化したノードを返す" },
      "引数": { "previous": "変更前の建物IDごとの供給状態" },
      "戻り値": { "Map<BuildingId, UtilityLevel>": "状態が変わった（または新規追加された）建物IDと新しい供給状態" }
    }
    */
    fun changedLevels(previous: Map<BuildingId, UtilityLevel>): Map<BuildingId, UtilityLevel> {
        val changed = LinkedHashMap<BuildingId, UtilityLevel>()
        for (component in components()) {
            recordChangedLevels(component, previous, changed)
        }
        return changed
    }

    /*
    {
      "責務": { "exportNodes": "登録済みの全ノードの供給・需要を建物ID昇順で返す（保存用）" },
      "戻り値": { "List<UtilityNodeSnapshot>": "ノード状態の写し" }
    }
    */
    fun exportNodes(): List<UtilityNodeSnapshot> =
        adjacency.keys.sortedBy { it.raw }.map { id ->
            UtilityNodeSnapshot(id, supplyByNode[id] ?: 0L, demandByNode[id] ?: 0L)
        }

    /*
    {
      "責務": { "exportEdges": "登録済みの全無向辺を重複なく昇順で返す（保存用）" },
      "戻り値": { "List<Pair<BuildingId, BuildingId>>": "a.raw < b.raw の組の一覧" }
    }
    */
    fun exportEdges(): List<Pair<BuildingId, BuildingId>> {
        val seen = LinkedHashSet<Pair<BuildingId, BuildingId>>()
        for (id in adjacency.keys.sortedBy { it.raw }) {
            collectSortedEdges(id, seen)
        }
        return seen.toList()
    }

    /*
    {
      "責務": { "collectSortedEdges": "指定ノードから番号の大きい隣接ノードへの辺だけを集める" },
      "引数": {
        "id": "起点ノード",
        "out": "重複なしの辺集合"
      },
      "副作用": { "out": "辺を追加する" }
    }
    */
    private fun collectSortedEdges(
        id: BuildingId,
        out: MutableSet<Pair<BuildingId, BuildingId>>,
    ) {
        val neighbors = adjacency[id] ?: return
        for (neighbor in neighbors.sortedBy { it.raw }) {
            if (neighbor.raw > id.raw) {
                out.add(id to neighbor)
            }
        }
    }

    /*
    {
      "責務": { "recordChangedLevels": "1成分内のノードについて、前回と異なる供給レベルだけを記録する" },
      "引数": {
        "component": "対象接続成分の状態",
        "previous": "前回の供給レベル",
        "changed": "差分を記録するマップ"
      },
      "副作用": { "changed": "差分エントリを追加する" }
    }
    */
    private fun recordChangedLevels(
        component: UtilityComponentStatus,
        previous: Map<BuildingId, UtilityLevel>,
        changed: MutableMap<BuildingId, UtilityLevel>,
    ) {
        for (node in component.nodes) {
            if (previous[node] != component.level) {
                changed[node] = component.level
            }
        }
    }

    /*
    {
      "責務": { "ensureNode": "ノードを隣接表に登録し、その隣接集合を返す" },
      "引数": { "id": "登録する建物ID" },
      "戻り値": { "MutableSet<BuildingId>": "ノードの隣接集合" }
    }
    */
    private fun ensureNode(id: BuildingId): MutableSet<BuildingId> {
        return adjacency.getOrPut(id) { LinkedHashSet() }
    }

    /*
    {
      "責務": { "collectComponent": "指定した開始ノードから到達可能な接続成分を昇順で返す" },
      "引数": { "start": "探索開始ノード" },
      "戻り値": { "List<BuildingId>": "成分内の建物ID一覧（raw昇順）" }
    }
    */
    private fun collectComponent(start: BuildingId): List<BuildingId> {
        val seen = HashSet<BuildingId>()
        val queue = ArrayDeque<BuildingId>()
        seen.add(start)
        queue.addLast(start)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            enqueueUnseen(current, seen, queue)
        }
        return seen.sortedBy { it.raw }
    }

    /*
    {
      "責務": { "enqueueUnseen": "未訪問の隣接ノードを探索キューに追加する" },
      "引数": {
        "current": "現在処理中のノード",
        "seen": "訪問済み集合",
        "queue": "BFSキュー"
      },
      "副作用": { "seen": "未訪問ノードを追加", "queue": "未訪問ノードを追加" }
    }
    */
    private fun enqueueUnseen(
        current: BuildingId,
        seen: MutableSet<BuildingId>,
        queue: ArrayDeque<BuildingId>,
    ) {
        val neighbors = adjacency[current] ?: return
        for (neighbor in neighbors) {
            if (seen.add(neighbor)) {
                queue.addLast(neighbor)
            }
        }
    }

    /*
    {
      "責務": { "buildStatus": "接続成分の総供給・総需要を集計して状態を組み立てる" },
      "引数": { "nodes": "成分内の建物ID一覧" },
      "戻り値": { "UtilityComponentStatus": "集計済みの成分状態" }
    }
    */
    private fun buildStatus(nodes: List<BuildingId>): UtilityComponentStatus {
        var totalSupply = 0L
        var totalDemand = 0L
        for (node in nodes) {
            totalSupply += supplyByNode[node] ?: 0L
            totalDemand += demandByNode[node] ?: 0L
        }
        val deficit = if (totalDemand > totalSupply) totalDemand - totalSupply else 0L
        val level = classifyLevel(totalSupply, totalDemand)
        return UtilityComponentStatus(nodes, totalSupply, totalDemand, deficit, level)
    }

    /*
    {
      "責務": { "classifyLevel": "総供給と総需要から供給レベルを判定する" },
      "引数": {
        "totalSupply": "成分内の総供給量",
        "totalDemand": "成分内の総需要量"
      },
      "戻り値": { "UtilityLevel": "供給レベル" }
    }
    */
    private fun classifyLevel(totalSupply: Long, totalDemand: Long): UtilityLevel {
        if (totalSupply <= 0L) return UtilityLevel.UNAVAILABLE
        if (totalSupply >= totalDemand) return UtilityLevel.AVAILABLE
        return UtilityLevel.LIMITED
    }
}
