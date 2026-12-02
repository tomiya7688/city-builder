package com.tomiya.citybuilder.benchmark

import com.tomiya.citybuilder.process.ArrivalScheduler
import com.tomiya.citybuilder.process.EventPhase
import com.tomiya.citybuilder.process.EventQueue
import com.tomiya.citybuilder.process.GroupKey
import com.tomiya.citybuilder.process.GroupRegistry
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.process.TravelPrediction
import com.tomiya.citybuilder.process.WorldFingerprint
import com.tomiya.citybuilder.shared.EntityId
import java.lang.management.ManagementFactory
import java.util.TreeMap

// 分岐・失効の計測の固定条件（結果と一緒に記録する）
private const val STRESS_SEED = 20261202L
private const val SHARED_SPREAD_MS = 9_000L
private const val BRANCHING_SPREAD_MS = 100_000_000L
private const val REANCHOR_ROUNDS = 3
private const val STRESS_REPEATS = 3

/*
{
  "責務": { "runStress": "分岐の増大と大量の失効の計測を行い、結果を表示する" },
  "処理": [
    "環境と条件を表示する",
    "到達時刻が束になる条件と、ほぼ分岐する条件の両方で、逐次と共有の最終状態を比べる",
    "全個体の速度を繰り返し変え、旧い予約の蓄積と取消しの効果を測る"
  ],
  "引数": { "sizes": "個体数の一覧" },
  "副作用": { "標準出力": "計測結果を出す" },
  "エラー": { "IllegalStateException": "方式間で最終状態が一致しない" }
}
*/
fun runStress(sizes: List<Int>) {
    val rt = Runtime.getRuntime()
    println("stress-env: java=${System.getProperty("java.version")} cpus=${rt.availableProcessors()} maxHeapMb=${rt.maxMemory() / (1024 * 1024)}")
    println("stress-cond: seed=$STRESS_SEED sharedSpreadMs=$SHARED_SPREAD_MS branchingSpreadMs=$BRANCHING_SPREAD_MS reanchorRounds=$REANCHOR_ROUNDS repeats=$STRESS_REPEATS (median)")
    // 温め
    stressBranching(10_000, BRANCHING_SPREAD_MS)
    stressReanchor(10_000)
    sizes.forEach { n ->
        val sharedSeq = (1..STRESS_REPEATS).map { stressBranching(n, SHARED_SPREAD_MS, batch = false) }
        val sharedBatch = (1..STRESS_REPEATS).map { stressBranching(n, SHARED_SPREAD_MS, batch = true) }
        val branchSeq = (1..STRESS_REPEATS).map { stressBranching(n, BRANCHING_SPREAD_MS, batch = false) }
        val branchBatch = (1..STRESS_REPEATS).map { stressBranching(n, BRANCHING_SPREAD_MS, batch = true) }
        // 方式間で最終状態が一致しなければ比較しない
        check(sharedSeq.first().fingerprint == sharedBatch.first().fingerprint &&
            branchSeq.first().fingerprint == branchBatch.first().fingerprint) {
            "方式間で最終状態が一致しません（n=$n）"
        }
        println("branch-row: spread=$SHARED_SPREAD_MS n=$n sequentialMs=${median(sharedSeq.map { it.ms })} batchMs=${median(sharedBatch.map { it.ms })} batchEvents=${sharedBatch.first().events} sequentialRange=${range(sharedSeq.map { it.ms })} batchRange=${range(sharedBatch.map { it.ms })}")
        println("branch-row: spread=$BRANCHING_SPREAD_MS n=$n sequentialMs=${median(branchSeq.map { it.ms })} batchMs=${median(branchBatch.map { it.ms })} batchEvents=${branchBatch.first().events} sequentialRange=${range(branchSeq.map { it.ms })} batchRange=${range(branchBatch.map { it.ms })}")
        val reanchors = (1..STRESS_REPEATS).map { stressReanchor(n) }
        println("reanchor-row: n=$n rounds=$REANCHOR_ROUNDS ms=${median(reanchors.map { it.ms })} range=${range(reanchors.map { it.ms })} cancels=${reanchors.first().cancels} maxStored=${reanchors.first().maxStored} live=${reanchors.first().live} maxStoredPerLive=${"%.2f".format(reanchors.first().maxStored.toDouble() / reanchors.first().live)} drained=${reanchors.first().drained}")
    }
}

// 中央値（偶数個のときは中央の二つの平均）
private fun median(values: List<Double>): String {
    val sorted = values.sorted()
    val mid = sorted.size / 2
    val value = if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2
    return "%.1f".format(value)
}

// 最小〜最大の範囲（反復のばらつきを示す）
private fun range(values: List<Double>): String = "%.1f-%.1f".format(values.min(), values.max())

/*
{
  "責務": { "StressResult": "分岐の計測一回分の結果" },
  "フィールド": {
    "ms": "処理時間（ミリ秒）",
    "events": "取り出したイベント数",
    "fingerprint": "最終状態のハッシュ"
  },
  "処理": ["値を保持する"]
}
*/
private final data class StressResult(val ms: Double, val events: Long, val fingerprint: String)

/*
{
  "責務": { "stressBranching": "到達時刻の散らばり具合（spread）を変えて、逐次か束の方式で最終状態まで処理する" },
  "処理": [
    "全個体を区間1に置く",
    "到達時刻を散らばりに応じて決める",
    "逐次は個体ごとに予約、束は到達時刻ごとに一つ予約して処理する",
    "処理時間と最終ハッシュを返す"
  ],
  "引数": {
    "n": "個体数",
    "spread": "到達時刻の範囲（ミリ秒）",
    "batch": "束で処理するならtrue"
  },
  "戻り値": { "result": "計測結果" }
}
*/
private fun stressBranching(n: Int, spread: Long, batch: Boolean = true): StressResult {
    val registry = GroupRegistry()
    val from = GroupKey(1L, 0L, 1L)
    val to = GroupKey(2L, 0L, 1L)
    (1..n).forEach { registry.register(EntityId(it.toLong()), from) }
    val queue = EventQueue()
    val buckets = TreeMap<Long, MutableList<EntityId>>()
    (1..n).forEach { id ->
        val time = arrivalMs(id.toLong(), spread)
        if (batch) {
            buckets.getOrPut(time) { ArrayList() }.add(EntityId(id.toLong()))
        } else {
            queue.schedule(time, 0, EventPhase.MOVE_COMPLETE, id.toLong())
        }
    }
    if (batch) buckets.keys.forEach { time -> queue.schedule(time, 0, EventPhase.MOVE_COMPLETE, time) }
    val clock = SimulationClock()
    val gcBefore = gcMs()
    val start = System.nanoTime()
    var events = 0L
    while (true) {
        val event = queue.popNext() ?: break
        clock.advanceTo(event.scheduledAtMs)
        val movers = if (batch) buckets.remove(event.payload as Long) ?: emptyList() else listOf(EntityId(event.payload as Long))
        registry.transfer(movers, to)
        events++
    }
    val ms = (System.nanoTime() - start) / 1_000_000.0
    val gc = gcMs() - gcBefore
    if (gc > 0) println("gc-note: n=$n spread=$spread batch=$batch gcMs=$gc")
    return StressResult(ms, events, WorldFingerprint().compute(registry, clock.tick))
}

/*
{
  "責務": { "StressReanchor": "全個体の速度を繰り返し変えた計測の結果" },
  "フィールド": {
    "ms": "再アンカーと取消しの処理時間（ミリ秒）",
    "cancels": "取り消した予約の総数",
    "maxStored": "計測中に格納された要素数の最大値",
    "live": "最後の有効な予約数",
    "drained": "最後まで取り出した個体数（全員が一度だけ到達すること）"
  },
  "処理": ["値を保持する"]
}
*/
private final data class StressReanchor(val ms: Double, val cancels: Long, val maxStored: Int, val live: Int, val drained: Int)

/*
{
  "責務": { "stressReanchor": "全個体の速度を複数回変え、予約の蓄積と取消しの効果を測る" },
  "処理": [
    "各個体に長さの違う区間を割り当て、到達予約を入れる",
    "毎回、全個体の速度を変えて再アンカーする（旧予約は取り消される）",
    "格納数の最大値を記録する",
    "最後に全個体を取り出し、到達時刻が最終の予測と一致するか数える"
  ],
  "引数": { "n": "個体数" },
  "戻り値": { "result": "計測結果" },
  "エラー": { "IllegalStateException": "取り消せない予約がある、または到達時刻が最終予測と一致しない" }
}
*/
private fun stressReanchor(n: Int): StressReanchor {
    val queue = EventQueue()
    val scheduler = ArrivalScheduler(queue)
    // 初期の速度は1000mm/s。到達時刻が個体ごとに散るように区間長を決める
    (1..n).forEach { id ->
        val length = arrivalMs(id.toLong(), SHARED_SPREAD_MS)
        scheduler.start(EntityId(id.toLong()), TravelPrediction(length, 0L, 0L, 1_000L))
    }
    var maxStored = queue.storedCount()
    var cancels = 0L
    val start = System.nanoTime()
    // 毎回、全個体の速度を変える（0ms時点の再アンカー）
    for (round in 1..REANCHOR_ROUNDS) {
        val newSpeed = 1_000L + round
        (1..n).forEach { id ->
            scheduler.reanchor(EntityId(id.toLong()), 0L, newSpeed)
            cancels++
            if (queue.storedCount() > maxStored) maxStored = queue.storedCount()
        }
    }
    val ms = (System.nanoTime() - start) / 1_000_000.0
    val live = queue.liveCount()
    // 最後の予測どおりに全員が到達するか確かめる（旧予約は一度も出ない）
    var drained = 0
    val arrivals = HashMap<Long, Long>()
    while (true) {
        val (id, at) = scheduler.popNextArrival() ?: break
        drained++
        arrivals[id.raw] = at
    }
    (1..n).forEach { id ->
        val length = arrivalMs(id.toLong(), SHARED_SPREAD_MS)
        val expected = TravelPrediction(length, 0L, 0L, 1_000L + REANCHOR_ROUNDS).reanchor(0L, 1_000L + REANCHOR_ROUNDS).arrivalAtMs()
        check(arrivals[id.toLong()] == expected) { "到達時刻が最終の予測と一致しません: id=$id" }
    }
    return StressReanchor(ms, cancels, maxStored, live, drained)
}

/*
{
  "責務": { "arrivalMs": "個体の到達時刻を、散らばりの範囲に応じた固定の式で決める" },
  "処理": ["個体IDと固定の係数から疑似的に散らした値を作る", "1からspreadの範囲に収める"],
  "引数": { "id": "個体ID", "spread": "範囲（ミリ秒）" },
  "戻り値": { "timeMs": "到達時刻（ミリ秒、1以上）" }
}
*/
private fun arrivalMs(id: Long, spread: Long): Long {
    val mixed = (id * 2654435761L + STRESS_SEED) and 0x7fffffffL
    return 1L + mixed % spread
}

/*
{
  "責務": { "gcMs": "JVMの全GCの累計時間（ミリ秒）を返す" },
  "処理": ["各GCの累計時間を合計する"],
  "戻り値": { "ms": "累計時間" }
}
*/
private fun gcMs(): Long = ManagementFactory.getGarbageCollectorMXBeans().sumOf { maxOf(0L, it.collectionTime) }
