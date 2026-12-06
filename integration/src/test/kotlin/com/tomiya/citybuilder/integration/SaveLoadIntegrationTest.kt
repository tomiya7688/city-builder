package com.tomiya.citybuilder.integration

import com.tomiya.citybuilder.data.SaveFileStore
import com.tomiya.citybuilder.process.EventPhase
import com.tomiya.citybuilder.process.EventQueue
import com.tomiya.citybuilder.process.GroupKey
import com.tomiya.citybuilder.process.GroupRegistry
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.process.WorldFingerprint
import com.tomiya.citybuilder.process.TrafficGraph
import com.tomiya.citybuilder.process.WorldParts
import com.tomiya.citybuilder.process.WorldSnapshotter
import com.tomiya.citybuilder.shared.EntityId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

// Process と Data をまたぐ統合試験。保存→読込→復元→再開が、中断しない場合と同じ結果になることを確かめる（C10 の統合版）
final class SaveLoadIntegrationTest {

    @TempDir
    lateinit var folder: Path

    // 一回の実行の結果（処理の順序・最終ハッシュ・時刻）
    private final class Run(val trace: List<String>, val fingerprint: String, val tick: Long)

    // 初期の世界（時計・集団・キュー）を作る
    private fun freshWorld(): Triple<SimulationClock, GroupRegistry, EventQueue> {
        val registry = GroupRegistry()
        (1L..20L).forEach { registry.register(EntityId(it), GroupKey(1L, 0L, 1L)) }
        val queue = EventQueue()
        (1L..5L).forEach { queue.schedule(it * 1_000L, 0, EventPhase.MOVE_COMPLETE, it) }
        // 同時刻（3秒）の二つのイベント
        queue.schedule(3_000L, 0, EventPhase.CONDITION, 100L)
        queue.schedule(3_000L, 0, EventPhase.BOUNDARY, 200L)
        return Triple(SimulationClock(), registry, queue)
    }

    // 指定の数だけイベントを処理する（stopAfter が null なら最後まで）。途中では保存値を返す
    private fun play(world: Triple<SimulationClock, GroupRegistry, EventQueue>, stopAfter: Int?): Pair<Run, com.tomiya.citybuilder.shared.WorldSnapshot?> {
        val (clock, registry, queue) = world
        val trace = mutableListOf<String>()
        var popped = 0
        var snapshot: com.tomiya.citybuilder.shared.WorldSnapshot? = null
        while (true) {
            val event = queue.popNext() ?: break
            clock.advanceTo(event.scheduledAtMs)
            popped++
            trace.add("${event.scheduledAtMs}/${event.phase}/${event.stableSequence}/${event.payload}")
            // 処理の順序に依存する移動（先頭2人を、内容に応じた区間へ）
            val movers = registry.allIds().filter { registry.keyOf(it)?.segmentId == 1L }.sortedBy { it.raw }.take(2)
            registry.transfer(movers, GroupKey((event.payload as Long) % 3 + 2, 0L, 1L))
            if (popped == stopAfter) {
                snapshot = WorldSnapshotter().capture(WorldParts.empty(clock, registry, queue))
                break
            }
        }
        return Run(trace, WorldFingerprint().compute(registry, clock.tick), clock.tick) to snapshot
    }

    // 保存して読み込み、復元して続けた結果が、中断しない場合と一致することを確認する
    @Test
    fun saveLoadResumeMatchesUninterruptedRun() {
        val (whole, _) = play(freshWorld(), stopAfter = null)
        // 同時刻の二つ目のイベントの直後で止める
        val (_, saved) = play(freshWorld(), stopAfter = 4)
        val store = SaveFileStore(folder)
        store.save("slot1", saved!!, "world-01")
        // ファイルから読み、復元して残りを続ける
        val restored = WorldSnapshotter().restore(store.load("slot1"), TrafficGraph.create(emptyList(), emptyList(), emptySet()))
        val (resumed, _) = play(Triple(restored.clock, restored.registry, restored.queue), stopAfter = null)
        assertEquals(whole.trace.drop(4), resumed.trace)
        assertEquals(whole.fingerprint, resumed.fingerprint)
        assertEquals(whole.tick, resumed.tick)
    }

    // 保存ファイルが壊れていれば読込で止まり、復元へ進まないことを確認する（現行の世界は残る）
    @Test
    fun corruptedSaveStopsBeforeRestore() {
        val (_, saved) = play(freshWorld(), stopAfter = 4)
        val store = SaveFileStore(folder)
        store.save("slot1", saved!!, "world-01")
        val file = folder.resolve("slot1.citysave")
        Files.writeString(file, Files.readString(file).replace("TICK 3000", "TICK 3001"))
        // 読込の段階で拒否され、復元の処理に進まない
        assertThrows(IllegalArgumentException::class.java) { store.load("slot1") }
    }
}
