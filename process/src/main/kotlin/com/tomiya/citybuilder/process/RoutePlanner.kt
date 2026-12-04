package com.tomiya.citybuilder.process

/*
{
  "責務": { "RoutePlanner": "閉鎖された境界を除いて、区間から区間への経路（境界の列）を求める" },
  "フィールド": {},
  "処理": [
    "出発区間から境界をたどる幅優先探索を行う",
    "閉鎖された境界は通らない",
    "最初に到達した経路（境界数が最少）を、前の境界をたどって組み立てる"
  ],
  "副作用": {},
  "補足": ["同じ入力では同じ経路を返す（境界の登録順で同順位を決める）", "経路の選択の評価（距離・混雑）は含まない"]
}
*/
final class RoutePlanner {

    /*
    {
      "責務": { "plan": "出発区間から目的区間までの、閉鎖を避けた経路を返す" },
      "処理": [
        "出発と目的が同じなら空の経路を返す",
        "幅優先で閉鎖以外の境界をたどり、各区間に至った境界を記録する",
        "目的区間に至ったら、記録をたどって境界の列を作る"
      ],
      "引数": {
        "graph": "交通グラフ（読み取りのみ）",
        "from": "出発区間",
        "to": "目的区間",
        "closed": "閉鎖されている境界の集合"
      },
      "戻り値": { "route": "境界の列。到達できなければnull" }
    }
    */
    fun plan(graph: TrafficGraph, from: SegmentId, to: SegmentId, closed: Set<BoundaryId>): List<Boundary>? {
        // 出発と目的が同じなら、進む境界は要らない
        if (from == to) return emptyList()
        // 各区間に至った境界（前の区間の情報を辿れる）
        val arrivedVia = HashMap<SegmentId, Boundary>()
        val visited = hashSetOf(from)
        val queue = ArrayDeque<SegmentId>().apply { add(from) }
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            if (expand(graph, current, to, closed, visited, arrivedVia, queue)) {
                return rebuild(arrivedVia, from, to)
            }
        }
        return null
    }

    /*
    {
      "責務": { "expand": "一つの区間から閉鎖以外の境界をたどり、未訪問の区間を記録して待ち行列へ入れる。目的に着いたらtrue" },
      "処理": [
        "出発区間から出る境界を一つずつ見る",
        "閉鎖された境界と訪問済みの区間は飛ばす",
        "初めて着いた区間は、至った境界を記録して待ち行列へ入れる",
        "目的の区間に着いたらtrueを返す"
      ],
      "引数": {
        "graph": "交通グラフ",
        "current": "出発区間",
        "to": "目的区間",
        "closed": "閉鎖された境界",
        "visited": "訪問済みの区間（更新する）",
        "arrivedVia": "区間に至った境界（更新する）",
        "queue": "次に調べる区間（更新する）"
      },
      "戻り値": { "reached": "目的の区間に着いたらtrue" }
    }
    */
    private fun expand(
        graph: TrafficGraph,
        current: SegmentId,
        to: SegmentId,
        closed: Set<BoundaryId>,
        visited: MutableSet<SegmentId>,
        arrivedVia: MutableMap<SegmentId, Boundary>,
        queue: ArrayDeque<SegmentId>,
    ): Boolean {
        for (boundary in graph.boundariesFrom(current)) {
            if (boundary.id in closed || !visited.add(boundary.to)) continue
            arrivedVia[boundary.to] = boundary
            if (boundary.to == to) return true
            queue.addLast(boundary.to)
        }
        return false
    }

    /*
    {
      "責務": { "rebuild": "目的区間に至る境界を、出発区間まで逆にたどって並べる" },
      "処理": ["目的区間に至った境界から出発区間まで遡る", "順序を出発から目的へ直す"],
      "引数": { "arrivedVia": "区間ごとに至った境界", "from": "出発区間", "to": "目的区間" },
      "戻り値": { "route": "出発から目的までの境界の列" }
    }
    */
    private fun rebuild(arrivedVia: Map<SegmentId, Boundary>, from: SegmentId, to: SegmentId): List<Boundary> {
        val reversed = ArrayList<Boundary>()
        var cursor = to
        // 出発区間に戻るまで、直前の境界をたどる
        while (cursor != from) {
            val boundary = arrivedVia.getValue(cursor)
            reversed.add(boundary)
            cursor = boundary.from
        }
        return reversed.asReversed().toList()
    }
}
