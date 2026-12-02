package com.tomiya.citybuilder.benchmark

import com.tomiya.citybuilder.process.EventPhase
import com.tomiya.citybuilder.process.EventQueue
import com.tomiya.citybuilder.process.GroupKey
import com.tomiya.citybuilder.process.GroupRegistry
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.process.WorldFingerprint
import com.tomiya.citybuilder.shared.EntityId
import java.lang.management.ManagementFactory
import java.util.TreeMap

// 計測の固定条件。結果と一緒に記録する
private const val TRAVEL_SEED = 20261201L
private const val REPEATS = 3

/*
{
  "責務": { "Phase0Benchmark": "逐次方式と共有（最早到着バッチ）方式の計測を行い、結果を表示する" },
  "フィールド": {},
  "処理": [
    "実行環境と条件を表示する",
    "小さい条件で温める",
    "各規模で両方式を繰り返し計測し、最終状態のハッシュが一致することを確かめる",
    "中央値を表示する"
  ],
  "副作用": { "標準出力": "計測結果を出す" },
  "補足": ["計測時間はナノ秒の差分。GCは別に時間を集計する", "ハッシュが一致しない場合は計測結果を採用せず失敗させる"]
}
*/
fun main(args: Array<String>) {
    // 「stress」で始まる場合は分岐・失効の計測を行う
    if (args.firstOrNull() == "stress") {
        val stressSizes = if (args.size <= 1) listOf(10_000, 100_000, 1_000_000) else args.drop(1).map { it.toInt() }
        runStress(stressSizes)
        return
    }
    val sizes = if (args.isEmpty()) listOf(10_000, 100_000, 1_000_000) else args.map { it.toInt() }
    printEnvironment()
    // JITの温め（小さい規模で両方式を一度ずつ）
    runSequential(10_000)
    runBatch(10_000)
    sizes.forEach { n ->
        val sequential = (1..REPEATS).map { runSequential(n) }
        val batch = (1..REPEATS).map { runBatch(n) }
        // 両方式の最終状態が一致しなければ、速度の比較に意味がない
        check(sequential.map { it.fingerprint }.toSet() == batch.map { it.fingerprint }.toSet()) {
            "方式間で最終状態が一致しません（n=$n）"
        }
        printRow("sequential", n, sequential)
        printRow("batch", n, batch)
    }
}

/*
{
  "責務": { "Measurement": "一回の計測結果を表す" },
  "フィールド": {
    "elapsedMs": "処理時間（ミリ秒）",
    "gcMs": "計測中のGC時間（ミリ秒）",
    "popped": "取り出したイベント数",
    "fingerprint": "最終状態のハッシュ"
  },
  "処理": ["値を保持する"]
}
*/
private final data class Measurement(val elapsedMs: Double, val gcMs: Long, val popped: Long, val fingerprint: String)

/*
{
  "責務": { "runSequential": "個体ごとに到達予約を一つずつ入れ、一件ずつ処理する（基準）" },
  "処理": ["全個体を区間1に置く", "個体ごとの到達時刻で予約する", "予約を順に取り出して個体を区間2へ移す"],
  "引数": { "n": "個体数" },
  "戻り値": { "measurement": "計測結果" }
}
*/
private fun runSequential(n: Int): Measurement {
    val registry = GroupRegistry()
    val from = GroupKey(1L, 0L, 1L)
    val to = GroupKey(2L, 0L, 1L)
    (1..n).forEach { registry.register(EntityId(it.toLong()), from) }
    val queue = EventQueue()
    (1..n).forEach { id -> queue.schedule(travelMs(id.toLong()), 0, EventPhase.MOVE_COMPLETE, id.toLong()) }
    val clock = SimulationClock()
    return measure {
        var popped = 0L
        while (true) {
            val event = queue.popNext() ?: break
            clock.advanceTo(event.scheduledAtMs)
            registry.transfer(listOf(EntityId(event.payload as Long)), to)
            popped++
        }
        popped
    }.let { (m, popped) -> m.copy(popped = popped, fingerprint = fingerprintOf(registry, clock)) }
}

/*
{
  "責務": { "runBatch": "同じ到達時刻の個体をまとめ、時刻ごとに一つだけ予約して一括で移す（共有方式）" },
  "処理": ["到達時刻ごとに個体を束ねる", "時刻ごとに一つ予約する", "予約を取り出すたびに、その時刻の束を一括で移す"],
  "引数": { "n": "個体数" },
  "戻り値": { "measurement": "計測結果" }
}
*/
private fun runBatch(n: Int): Measurement {
    val registry = GroupRegistry()
    val from = GroupKey(1L, 0L, 1L)
    val to = GroupKey(2L, 0L, 1L)
    (1..n).forEach { registry.register(EntityId(it.toLong()), from) }
    // 到達時刻ごとの個体の束（時刻順に並ぶ）
    val buckets = TreeMap<Long, MutableList<EntityId>>()
    (1..n).forEach { id -> buckets.getOrPut(travelMs(id.toLong())) { ArrayList() }.add(EntityId(id.toLong())) }
    val queue = EventQueue()
    buckets.keys.forEach { time -> queue.schedule(time, 0, EventPhase.MOVE_COMPLETE, time) }
    val clock = SimulationClock()
    return measure {
        var popped = 0L
        while (true) {
            val event = queue.popNext() ?: break
            clock.advanceTo(event.scheduledAtMs)
            val batch = buckets.remove(event.payload as Long) ?: emptyList()
            registry.transfer(batch, to)
            popped++
        }
        popped
    }.let { (m, popped) -> m.copy(popped = popped, fingerprint = fingerprintOf(registry, clock)) }
}

/*
{
  "責務": { "measure": "処理の時間とGC時間を測る" },
  "処理": ["GCの累計時間を取る", "処理の前後の時刻を取る", "差分を返す"],
  "引数": { "block": "測る処理。取り出した件数を返す" },
  "戻り値": { "result": "計測結果と取り出し件数の組" }
}
*/
private fun measure(block: () -> Long): Pair<Measurement, Long> {
    val gcBefore = gcTimeMs()
    val start = System.nanoTime()
    val popped = block()
    val elapsed = (System.nanoTime() - start) / 1_000_000.0
    val gc = gcTimeMs() - gcBefore
    return Measurement(elapsed, gc, popped, "") to popped
}

/*
{
  "責務": { "travelMs": "個体の到達時刻を固定の式で決める（同じ個体は常に同じ時刻）" },
  "処理": ["個体IDと固定の係数から疑似的に散らした値を作る", "1000〜9999ミリ秒の範囲に収める"],
  "引数": { "id": "個体ID" },
  "戻り値": { "timeMs": "到達時刻（ミリ秒）" }
}
*/
private fun travelMs(id: Long): Long {
    val mixed = (id * 2654435761L + TRAVEL_SEED) and 0x7fffffffL
    return 1_000L + mixed % 9_000L
}

/*
{
  "責務": { "fingerprintOf": "最終状態のハッシュを作る（計測の外で呼ぶ）" },
  "処理": ["時刻と集団登録から、既存のWorldFingerprintでハッシュを作る"],
  "引数": { "registry": "最終の集団登録", "clock": "最終の論理時刻" },
  "戻り値": { "hash": "ハッシュ値" }
}
*/
private fun fingerprintOf(registry: GroupRegistry, clock: SimulationClock): String =
    WorldFingerprint().compute(registry, clock.tick)

/*
{
  "責務": { "gcTimeMs": "JVMの全GCの累計時間を返す" },
  "処理": ["各GCの累計時間を合計する"],
  "戻り値": { "ms": "累計のGC時間（ミリ秒）" }
}
*/
private fun gcTimeMs(): Long =
    ManagementFactory.getGarbageCollectorMXBeans().sumOf { maxOf(0L, it.collectionTime) }

/*
{
  "責務": { "printEnvironment": "計測の実行環境と固定条件を表示する" },
  "処理": ["JVM・OS・CPU数・最大ヒープ・乱数の種・反復回数を表示する"],
  "副作用": { "標準出力": "環境情報を出す" }
}
*/
private fun printEnvironment() {
    val rt = Runtime.getRuntime()
    println("env: java=${System.getProperty("java.version")} vm=${System.getProperty("java.vm.name")}")
    println("env: os=${System.getProperty("os.name")} ${System.getProperty("os.arch")} cpus=${rt.availableProcessors()} maxHeapMb=${rt.maxMemory() / (1024 * 1024)}")
    println("cond: travelSeed=$TRAVEL_SEED travelRangeMs=1000..9999 repeats=$REPEATS (median) warmup=10000")
    println("cols: method n medianMs gcMsMedian popped")
}

/*
{
  "責務": { "printRow": "一つの規模・方式の中央値を一行で表示する" },
  "処理": ["処理時間の中央値を求める", "GC時間の中央値を求める", "一行にまとめて表示する"],
  "引数": { "method": "方式名", "n": "個体数", "runs": "計測結果の一覧" },
  "副作用": { "標準出力": "一行を出す" }
}
*/
private fun printRow(method: String, n: Int, runs: List<Measurement>) {
    val medianMs = runs.map { it.elapsedMs }.sorted()[runs.size / 2]
    val medianGc = runs.map { it.gcMs }.sorted()[runs.size / 2]
    println("row: method=$method n=$n medianMs=${"%.1f".format(medianMs)} gcMsMedian=$medianGc popped=${runs.first().popped}")
}
