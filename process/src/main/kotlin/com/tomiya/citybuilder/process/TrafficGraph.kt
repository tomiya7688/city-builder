package com.tomiya.citybuilder.process

/*
{
  "責務": { "TrafficGraph": "区間・境界・競合領域からなる有向グラフを、整合を検査して保持する" },
  "フィールド": {
    "segments": "区間ID → 区間（非公開）",
    "boundaries": "境界ID → 境界（非公開）",
    "outgoing": "区間ID → そこから出る境界の一覧（非公開）",
    "zones": "登録済みの競合領域ID集合（非公開）"
  },
  "処理": [
    "区間・境界・競合領域の重複を拒否する",
    "境界の端点と競合領域が存在するか検査する",
    "出発区間からの境界一覧を返す",
    "到達可能な区間を幅優先で求める"
  ],
  "エラー": {
    "IllegalArgumentException": "ID重複、存在しない端点・競合領域、構成の不正"
  },
  "補足": ["生成後は変更できない（不変）", "経路の選択や移動の判定は含まない（後続の処理）"]
}
*/
final class TrafficGraph private constructor(
    private val segments: Map<SegmentId, Segment>,
    private val boundaries: Map<BoundaryId, Boundary>,
    private val outgoing: Map<SegmentId, List<Boundary>>,
    private val zones: Set<ConflictZoneId>,
) {

    /*
    {
      "責務": { "segment": "区間IDから区間を返す" },
      "処理": ["マップから引く"],
      "引数": { "id": "区間ID" },
      "戻り値": { "segment": "区間。無ければnull" }
    }
    */
    fun segment(id: SegmentId): Segment? = segments[id]

    /*
    {
      "責務": { "segmentIds": "グラフにある区間IDの集合を返す" },
      "処理": ["区間の表のキーを複製して返す"],
      "戻り値": { "ids": "区間IDの集合" }
    }
    */
    fun segmentIds(): Set<SegmentId> = segments.keys.toSet()

    /*
    {
      "責務": { "boundary": "境界IDから境界を返す（保存からの復元に使う）" },
      "処理": ["境界の表から引く"],
      "引数": { "id": "境界ID" },
      "戻り値": { "boundary": "境界。無ければnull" }
    }
    */
    fun boundary(id: BoundaryId): Boundary? = boundaries[id]

    /*
    {
      "責務": { "boundariesFrom": "区間から出る境界の一覧を返す" },
      "処理": ["出発区間の境界を引く", "無ければ空の一覧にする"],
      "引数": { "from": "出発区間ID" },
      "戻り値": { "boundaries": "出発する境界の一覧（登録順）" }
    }
    */
    fun boundariesFrom(from: SegmentId): List<Boundary> = outgoing[from] ?: emptyList()

    /*
    {
      "責務": { "reachableFrom": "出発区間から境界をたどって到達できる区間の集合を返す" },
      "処理": ["出発区間を待ち行列に入れる", "境界をたどって未訪問の区間を追加する", "訪問済みの集合を返す"],
      "引数": { "start": "出発区間ID" },
      "戻り値": { "reachable": "出発区間を含む到達可能な区間の集合" }
    }
    */
    fun reachableFrom(start: SegmentId): Set<SegmentId> {
        // 訪問済みの区間。出発区間は必ず含める
        val visited = linkedSetOf(start)
        val queue = ArrayDeque<SegmentId>().apply { add(start) }
        while (queue.isNotEmpty()) {
            enqueueUnvisited(queue.removeFirst(), visited, queue)
        }
        return visited
    }

    /*
    {
      "責務": { "enqueueUnvisited": "区間から出る境界の先のうち、未訪問の区間を訪問済みに加えて待ち行列へ入れる" },
      "処理": ["出発区間の境界を一つずつ見る", "未訪問の進入先だけを訪問済みに加え、待ち行列へ入れる"],
      "引数": {
        "current": "出発区間",
        "visited": "訪問済みの区間（更新する）",
        "queue": "次に調べる区間の待ち行列（更新する）"
      },
      "副作用": { "visited": "未訪問の区間を加える", "queue": "未訪問の区間を入れる" }
    }
    */
    private fun enqueueUnvisited(
        current: SegmentId,
        visited: MutableSet<SegmentId>,
        queue: ArrayDeque<SegmentId>,
    ) {
        for (boundary in boundariesFrom(current)) {
            if (visited.add(boundary.to)) queue.addLast(boundary.to)
        }
    }

    companion object {
        /*
        {
          "責務": { "create": "区間・境界・競合領域から整合の取れたグラフを作る" },
          "処理": [
            "区間IDの重複を検査する",
            "境界IDの重複を検査する",
            "境界の端点が区間として存在するか検査する",
            "境界の競合領域が登録済みか検査する",
            "出発区間ごとの境界一覧を組み立てる"
          ],
          "引数": {
            "segments": "区間の一覧",
            "boundaries": "境界の一覧",
            "zones": "競合領域IDの集合"
          },
          "戻り値": { "graph": "検査を通過した不変のグラフ" },
          "エラー": { "IllegalArgumentException": "重複、存在しない端点や競合領域" }
        }
        */
        fun create(
            segments: List<Segment>,
            boundaries: List<Boundary>,
            zones: Set<ConflictZoneId>,
        ): TrafficGraph {
            // 区間IDの重複は、どの区間を指すか曖昧になるため拒否する
            val segmentMap = LinkedHashMap<SegmentId, Segment>()
            segments.forEach { segment ->
                require(segmentMap.put(segment.id, segment) == null) { "区間IDが重複しています: ${segment.id.raw}" }
            }
            // 境界IDの重複も同様に拒否する
            val boundaryMap = LinkedHashMap<BoundaryId, Boundary>()
            val outgoing = HashMap<SegmentId, MutableList<Boundary>>()
            boundaries.forEach { boundary ->
                require(boundaryMap.put(boundary.id, boundary) == null) { "境界IDが重複しています: ${boundary.id.raw}" }
                // 端点と競合領域が存在しない境界は、移動先や排他の判定ができないため拒否する
                require(segmentMap.containsKey(boundary.from)) { "境界の出発区間が存在しません: ${boundary.from.raw}" }
                require(segmentMap.containsKey(boundary.to)) { "境界の進入先区間が存在しません: ${boundary.to.raw}" }
                boundary.conflictZone?.let { zone ->
                    require(zone in zones) { "境界の競合領域が未登録です: ${zone.raw}" }
                }
                outgoing.getOrPut(boundary.from) { mutableListOf() }.add(boundary)
            }
            // 出発区間ごとの境界の一覧は複製して凍結する（外から書き換えられないように）
            val frozen = outgoing.mapValues { java.util.Collections.unmodifiableList(it.value.toList()) }
            return TrafficGraph(segmentMap, boundaryMap, frozen, zones.toSet())
        }
    }
}
