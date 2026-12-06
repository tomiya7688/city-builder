package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// TravelPrediction の到達時刻・進捗・再アンカーの計算を確認する（RUNTIME_PROTOCOL §5、CB-SDD 4.7）
final class TravelPredictionTest {

    // 到達時刻が残り距離と速度から切り上げで求まることを確認する
    @Test
    fun arrivalRoundsUpRemainingTime() {
        // 10000mm を 3000mm/s で進む（3333.33ms → 3334ms）
        assertEquals(3_334L, TravelPrediction(10_000L, 0L, 0L, 3_000L).arrivalAtMs())
    }

    // 進捗が速度に従い、区間長で頭打ちになることを確認する
    @Test
    fun traveledIsClampedAtSegmentLength() {
        val prediction = TravelPrediction(12_000L, 0L, 0L, 1_000L)
        assertEquals(3_000L, prediction.traveledAt(3_000L))
        assertEquals(12_000L, prediction.traveledAt(20_000L))
    }

    // 再アンカーが変更時刻までの位置を基準にし、瞬間移動しないことを確認する（CB-SDD 4.7 の例: 30m進んだ後に2m/s）
    @Test
    fun reanchorKeepsPositionContinuous() {
        // 100m を 1m/s で開始し、30秒で 2m/s に変える。残り70mは35秒で、到達は65秒
        val original = TravelPrediction(100_000L, 0L, 0L, 1_000L)
        val changed = original.reanchor(30_000L, 2_000L)
        assertEquals(30_000L, changed.traveledAt(30_000L))
        assertEquals(65_000L, changed.arrivalAtMs())
    }

    // 基準時刻より前の問い合わせや、速度0の再アンカーを拒否することを確認する
    @Test
    fun rejectsInvalidQueries() {
        val prediction = TravelPrediction(10_000L, 5_000L, 0L, 1_000L)
        assertThrows(IllegalArgumentException::class.java) { prediction.traveledAt(4_000L) }
        assertThrows(IllegalArgumentException::class.java) { prediction.reanchor(6_000L, 0L) }
    }

    // 取り消された旧予約が取り出されず、新予約だけが到達として出ることを確認する（早着・遅延の両方）
    @Test
    fun schedulerDeliversOnlyCurrentArrival() {
        val queue = EventQueue()
        val scheduler = ArrivalScheduler(queue)
        val id = EntityId(1L)
        scheduler.start(id, TravelPrediction(18_000L, 0L, 0L, 1_500L))
        // 早着: 2秒時点で2500mm/sに変える。旧12秒予約は取り消される
        assertEquals(8_000L, scheduler.reanchor(id, 2_000L, 2_500L))
        assertEquals(id to 8_000L, scheduler.popNextArrival())
        // 到達後は予約が無い
        assertNull(scheduler.popNextArrival())
        assertEquals(0, scheduler.trackedCount())
    }

    // 速度を変えない再アンカーを繰り返しても、到達時刻がずれないことを確認する（進捗を切り捨てない）
    @Test
    fun repeatedReanchorAtSameSpeedDoesNotDrift() {
        // 1000mm を 300mm/s で進む（到達3334ms）
        val original = TravelPrediction(1_000L, 0L, 0L, 300L)
        val reanchored = original.reanchor(1L, 300L).reanchor(2L, 300L).reanchor(3L, 300L)
        assertEquals(original.arrivalAtMs(), reanchored.arrivalAtMs())
    }

    // 区間の到着予測を基準時刻より前に作り直そうとすると失敗し、元の予測は変わらないことを確認する
    @Test
    fun failedReanchorLeavesSchedulerArrivalUnchanged() {
        val queue = EventQueue()
        val scheduler = ArrivalScheduler(queue)
        val id = EntityId(1L)
        scheduler.start(id, TravelPrediction(10_000L, 5_000L, 0L, 1_000L))
        assertThrows(IllegalArgumentException::class.java) { scheduler.reanchor(id, 4_000L, 500L) }
        assertEquals(id to 15_000L, scheduler.popNextArrival())
    }

    // 二重登録と、予約の無い個体の再アンカーを拒否することを確認する
    @Test
    fun schedulerRejectsDuplicateStartAndUnknownReanchor() {
        val scheduler = ArrivalScheduler(EventQueue())
        val id = EntityId(1L)
        scheduler.start(id, TravelPrediction(10_000L, 0L, 0L, 1_000L))
        assertThrows(IllegalArgumentException::class.java) { scheduler.start(id, TravelPrediction(10_000L, 0L, 0L, 1_000L)) }
        assertThrows(IllegalArgumentException::class.java) { scheduler.reanchor(EntityId(9L), 0L, 500L) }
    }

    // 到達が既に取り出された個体は再アンカーできず、予約の記録も変わらないことを確認する
    @Test
    fun reanchorAfterArrivalTakenIsRefused() {
        val queue = EventQueue()
        val scheduler = ArrivalScheduler(queue)
        val id = EntityId(1L)
        scheduler.start(id, TravelPrediction(1_000L, 0L, 0L, 1_000L))
        // 到達を直接取り出す（予約の記録は残る）
        queue.popNext()
        assertThrows(IllegalStateException::class.java) { scheduler.reanchor(id, 0L, 500L) }
        assertEquals(1, scheduler.trackedCount())
        assertEquals(1_000L, scheduler.predictionOf(id)?.arrivalAtMs())
    }
}
