package com.tomiya.citybuilder.process

/*
{
  "責務": { "GridlockDetector": "区間どうしが空きを待ち合って、どの区間も進まない循環（下流待ちの循環）を検出する（TRAFFIC_VERTICAL_SLICE §6.1）" },
  "フィールド": {
    "knownSegments": "グラフに存在する区間の集合（待ちの辺の検査に使う）"
  },
  "処理": [
    "待ちの辺を区間の順にたどり、同じ区間に戻る列を循環として取り出す",
    "循環の区間がすべて閾値以上進んでいないものだけを報告する"
  ],
  "副作用": {},
  "エラー": { "IllegalArgumentException": "閾値が負、停止の時刻が現在時刻より後、既知でない区間IDを含む" },
  "補足": [
    "待ちの辺は区間ごとに一つ（列の先頭が待つ先）。Map の型により、一区間が二つの先を持つ入力は表せないので拒否の処理はない（仕様の受入7のうち、この項目は型で満たす）",
    "競合領域の占有による待ちは含めない",
    "自動解消やテレポートは行わない。検出だけを返す"
  ]
}
*/
final class GridlockDetector(private val knownSegments: Set<SegmentId>) {

    /*
    {
      "責務": { "detect": "停止している循環を、重複なく並べて返す" },
      "処理": [
        "入力を検査する",
        "待ちの辺をたどり、戻る列を循環として集める（探索済みの区間は再び探さない）",
        "循環の全区間が閾値以上止まっているものだけを残す"
      ],
      "引数": {
        "waitsFor": "区間 → 先頭が待つ先の区間",
        "stalledSinceMs": "区間 → 先頭が最後に進んだ時刻（渡されない区間は停止とみなさない）",
        "nowMs": "現在時刻",
        "thresholdMs": "停止とみなす閾値（ミリ秒）"
      },
      "戻り値": { "gridlocks": "循環の一覧（循環内で最小のIDを先頭にし、待つ向きに並べる。並びは先頭のIDの昇順）" },
      "エラー": { "IllegalArgumentException": "閾値が負、停止の時刻が現在時刻より後、既知でない区間IDを含む" }
    }
    */
    fun detect(
        waitsFor: Map<SegmentId, SegmentId>,
        stalledSinceMs: Map<SegmentId, Long>,
        nowMs: Long,
        thresholdMs: Long,
    ): List<Gridlock> {
        require(thresholdMs >= 0L) { "閾値は 0 以上である必要があります: $thresholdMs" }
        checkKnown(waitsFor)
        stalledSinceMs.values.forEach { require(it <= nowMs) { "停止の時刻が現在時刻より後です: $it > $nowMs" } }
        val cycles = LinkedHashSet<List<SegmentId>>()
        val done = HashSet<SegmentId>()
        for (start in waitsFor.keys.sortedBy { it.raw }) {
            if (start in done) continue
            cycles.addAll(cyclesFrom(start, waitsFor, done))
        }
        return cycles
            .filter { cycle -> cycle.all { stalledLongEnough(it, stalledSinceMs, nowMs, thresholdMs) } }
            .sortedBy { it.first().raw }
            .map { Gridlock(it) }
    }

    /*
    {
      "責務": { "cyclesFrom": "一つの起点から待ちの辺をたどり、戻る列を循環として返す" },
      "処理": [
        "たどった区間を順に並べ、同じ区間に戻ったら、その位置から末尾までを循環とする",
        "行き止まりか、探索済みの区間に着いたら終わる"
      ],
      "引数": { "start": "起点の区間", "waitsFor": "待ちの辺", "done": "探索済みの区間（この呼び出しで増える）" },
      "戻り値": { "cycles": "見つけた循環（循環内で最小のIDを先頭にした並び）" }
    }
    */
    private fun cyclesFrom(start: SegmentId, waitsFor: Map<SegmentId, SegmentId>, done: MutableSet<SegmentId>): List<List<SegmentId>> {
        val path = ArrayList<SegmentId>()
        val index = HashMap<SegmentId, Int>()
        var current: SegmentId? = start
        val found = ArrayList<List<SegmentId>>()
        while (current != null && current !in done) {
            val at = index[current]
            if (at != null) {
                // 戻った位置から末尾までが循環
                found.add(canonical(path.subList(at, path.size).toList()))
                break
            }
            index[current] = path.size
            path.add(current)
            current = waitsFor[current]
        }
        done.addAll(path)
        return found
    }

    /*
    {
      "責務": { "canonical": "循環を、最小のIDを先頭にした並びにする（待つ向きは保つ）" },
      "処理": ["最小のIDの位置を探し、そこから回した並びを返す"],
      "引数": { "cycle": "循環の並び" },
      "戻り値": { "cycle": "正規化した並び" }
    }
    */
    private fun canonical(cycle: List<SegmentId>): List<SegmentId> {
        val least = cycle.indices.minBy { cycle[it].raw }
        return cycle.subList(least, cycle.size) + cycle.subList(0, least)
    }

    /*
    {
      "責務": { "stalledLongEnough": "区間が閾値以上止まっているかを返す（時刻が無い区間は止まっていないとみなす）" },
      "処理": ["停止の時刻が、現在時刻から閾値を引いた時刻以下なら真（差を取らない）"],
      "引数": { "segment": "区間", "stalledSinceMs": "停止の時刻", "nowMs": "現在時刻", "thresholdMs": "閾値" },
      "戻り値": { "stalled": "閾値以上止まっていれば真" }
    }
    */
    private fun stalledLongEnough(segment: SegmentId, stalledSinceMs: Map<SegmentId, Long>, nowMs: Long, thresholdMs: Long): Boolean {
        val since = stalledSinceMs[segment] ?: return false
        // 「経過 ≥ 閾値」は「停止の時刻 ≤ 現在時刻 − 閾値」と同じ（閾値は0以上）。差を取らないので極端な時刻でも溢れない
        return since <= nowMs - thresholdMs
    }

    /*
    {
      "責務": { "checkKnown": "待ちの辺がすべて既知の区間だけを使うか確かめる" },
      "処理": ["待つ側と待たれる側の区間が既知かを見る"],
      "引数": { "waitsFor": "待ちの辺" },
      "エラー": { "IllegalArgumentException": "既知でない区間IDを含む" }
    }
    */
    private fun checkKnown(waitsFor: Map<SegmentId, SegmentId>) {
        waitsFor.forEach { (from, to) ->
            require(from in knownSegments && to in knownSegments) { "既知でない区間IDを含みます: ${from.raw} → ${to.raw}" }
        }
    }
}

/*
{
  "責務": { "Gridlock": "停止している循環の一つを表す（区間の並びは待つ向き）" },
  "フィールド": { "segments": "循環の区間（循環内で最小のIDを先頭にした並び）" }
}
*/
final data class Gridlock(val segments: List<SegmentId>)
