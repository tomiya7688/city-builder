package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId
import com.tomiya.citybuilder.shared.ViewInterest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 表示範囲と論理結果の分離を確認する（RUNTIME_PROTOCOL §6、検証計画 C09 の縮小版）
final class VisibilitySeparationTest {

    // 同じ入力（移管と時刻進行）を、カメラを動かさない場合と100回動かす場合で実行し、正規状態のハッシュと全体数が一致することを確認する
    @Test
    fun cameraMovesDoNotChangeLogicalResult() {
        val withoutCamera = runScenario(cameraMoves = 0)
        val withCamera = runScenario(cameraMoves = 100)
        assertEquals(withoutCamera.fingerprint, withCamera.fingerprint)
        assertEquals(withoutCamera.totalCount, withCamera.totalCount)
        assertEquals(withoutCamera.tick, withCamera.tick)
    }

    // 投影は表示範囲の外のIDを消さず、表示数と非表示数の和が全体数と一致することを確認する
    @Test
    fun projectionKeepsOffscreenEntities() {
        val registry = GroupRegistry()
        (1L..10L).forEach { id ->
            registry.register(EntityId(id), GroupKey(segmentId = if (id <= 5) 1L else 2L, nextBoundaryId = 0L, travelModelRevision = 1L))
        }
        val view = CityViewProjector().project(registry, tick = 0L, interest = ViewInterest(setOf(1L)))
        assertEquals(5, view.visibleIds.size)
        assertEquals(10, view.totalCount)
        assertEquals(5, view.hiddenCount())
        // 投影を作っても登録は変わらず、整合も保たれている
        assertEquals(10, registry.allIds().size)
        assertTrue(registry.isConsistent())
    }

    // 表示範囲の集合を外から変更しても、投影が受け取った値は変わらないことを確認する
    @Test
    fun viewInterestIsDefensivelyCopied() {
        val source = mutableSetOf(1L)
        val interest = ViewInterest(source)
        source.add(2L)
        assertEquals(setOf(1L), interest.copiedSegments)
    }

    // 論理時刻や移動条件が変われば、ハッシュも変わることを確認する（ハッシュが比較の役に立つ）
    @Test
    fun fingerprintChangesWhenLogicalStateChanges() {
        val registry = GroupRegistry()
        registry.register(EntityId(1L), GroupKey(1L, 0L, 1L))
        val fingerprint = WorldFingerprint()
        val before = fingerprint.compute(registry, tick = 0L)
        assertNotEquals(before, fingerprint.compute(registry, tick = 1L))
        registry.transfer(listOf(EntityId(1L)), GroupKey(2L, 0L, 1L))
        assertNotEquals(before, fingerprint.compute(registry, tick = 0L))
    }

    // 投影の表示数が全体数を超える値は作れないことを確認する
    @Test
    fun cityViewRejectsVisibleExceedingTotal() {
        assertThrows(IllegalArgumentException::class.java) {
            com.tomiya.citybuilder.shared.CityView(0L, setOf(EntityId(1L), EntityId(2L)), totalCount = 1)
        }
    }

    // 同じ論理的な操作列を実行し、途中のカメラ操作の回数だけを変えて、最終の正規状態・時刻・ハッシュを返す
    private fun runScenario(cameraMoves: Int): ScenarioResult {
        val registry = GroupRegistry()
        val clock = SimulationClock()
        val queue = EventQueue()
        val projector = CityViewProjector()
        // 100人を区間1に置き、時刻を進めながら一部を区間2へ移す
        (1L..100L).forEach { registry.register(EntityId(it), GroupKey(1L, 0L, 1L)) }
        // 1秒ごとに区間2へ移す予約を積む（同じ時刻に同じ内容）
        for (step in 1L..10L) {
            queue.schedule(step * 1000L, 0, EventPhase.MOVE_COMPLETE, step)
        }
        var camera = 0
        while (true) {
            val event = queue.popNext() ?: break
            clock.advanceTo(event.scheduledAtMs)
            // 論理操作：この時刻に、残っている区間1の個体の一部を区間2へ移す
            val movers = registry.allIds().filter { registry.keyOf(it)?.segmentId == 1L }.sortedBy { it.raw }.take(10)
            registry.transfer(movers, GroupKey(2L, 0L, 1L))
            // 表示範囲の変更は、論理処理とは別に行う（ここでは投影だけを作る）
            repeat(cameraMoves / 10) {
                val interest = ViewInterest(if (camera++ % 2 == 0) setOf(1L) else setOf(2L))
                projector.project(registry, clock.tick, interest)
            }
        }
        return ScenarioResult(
            fingerprint = WorldFingerprint().compute(registry, clock.tick),
            totalCount = registry.allIds().size,
            tick = clock.tick,
        )
    }

    // シナリオの比較対象
    private final data class ScenarioResult(val fingerprint: String, val totalCount: Int, val tick: Long)
}
