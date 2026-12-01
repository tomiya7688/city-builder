package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Disabled
import org.junit.jupiter.api.Test

// Phase 0 の受入試験（VALIDATION_PLAN の C01〜C10）。実装済みの範囲だけを実行し、未実装の項目は理由を付けて無効化する
class Phase0AcceptanceTest {

    // C02: 同じ歩行モデルの3人が 5/6/7 秒に到達する。5秒で全員を到着済みにせず、時刻順に分岐する
    @Test
    fun c02ArrivalsBranchInTimeOrder() {
        val speed = 1_000L // mm/s。共通の歩行速度
        val people = listOf(EntityId(1L) to 5_000L, EntityId(2L) to 6_000L, EntityId(3L) to 7_000L)
        val queue = EventQueue()
        // 各自の区間長から到達時刻を求め、到達イベントを予約する
        people.forEach { (id, lengthMm) ->
            val segment = Segment(SegmentId(id.raw), lengthMm, capacity = 10)
            queue.schedule(segment.travelTimeMs(speed), 0, EventPhase.MOVE_COMPLETE, id)
        }
        val arrivedAt = mutableMapOf<EntityId, Long>()
        // 5秒の時点で到達したのは1人だけ
        val first = queue.popNext()!!
        arrivedAt[first.payload as EntityId] = first.scheduledAtMs
        assertEquals(5_000L, first.scheduledAtMs)
        assertEquals(1, arrivedAt.size)
        // 残りを時刻順に取り出すと、6秒・7秒の順に分岐する
        generateSequence { queue.popNext() }.forEach { arrivedAt[it.payload as EntityId] = it.scheduledAtMs }
        assertEquals(mapOf(EntityId(1L) to 5_000L, EntityId(2L) to 6_000L, EntityId(3L) to 7_000L), arrivedAt)
    }

    // C03: 進入容量100に1000IDが要求。許可100・待機900。退出後も再要求で全IDが失われない
    @Test
    fun c03CapacityPartialAdmissionKeepsEveryId() {
        val sidewalk = Segment(SegmentId(1L), 10_000L, capacity = 5_000)
        val crosswalk = Segment(SegmentId(2L), 12_000L, capacity = 100)
        val zone = ConflictZoneId(1L)
        val entry = Boundary(BoundaryId(10L), sidewalk.id, crosswalk.id, zone)
        val graph = TrafficGraph.create(listOf(sidewalk, crosswalk), listOf(entry), setOf(zone))
        val ledger = CapacityLedger(graph)
        val resolver = BoundaryResolver()
        val all = (1L..1000L).map { EntityId(it) }.toSet()
        val placements = all.associateWith { EntityPlacement(sidewalk.id, MoveState.WAITING_AT_BOUNDARY, 0L) }
        val admittedTotal = mutableSetOf<EntityId>()
        var pending = all
        // 1回目: 100人だけ許可、900人は容量待ち
        val first = resolver.decide(request(1L, pending, entry), placements, ledger, signalGreen = true)
        assertEquals(100, first.allowed.size)
        assertEquals(900, first.waiting.size)
        assertTrue(first.waiting.values.all { it == WaitReason.CAPACITY_FULL })
        ledger.admit(entry, first.allowed.size)
        admittedTotal.addAll(first.allowed)
        pending = pending - first.allowed
        // 退出（100人分）後に再要求しても、全IDは許可済みと待機のどちらかに必ず属する
        ledger.leave(crosswalk.id, zone, 100)
        val second = resolver.decide(request(2L, pending, entry), placements, ledger, signalGreen = true)
        assertEquals(100, second.allowed.size)
        assertEquals(pending, second.allowed + second.waiting.keys)
        ledger.admit(entry, second.allowed.size)
        admittedTotal.addAll(second.allowed)
        // 累積の許可は重複せず、総数は要求どおり
        assertEquals(200, admittedTotal.size)
    }

    // C04: t=7 で青への変更と進入要求が同時刻に起きる。位相の順で青を先に確定し、進入判定は青を参照する
    @Test
    fun c04SameInstantGreenIsAppliedBeforeEntry() {
        val queue = EventQueue()
        // 進入要求を先に登録しても、条件変更（位相20）が先に処理される
        queue.schedule(7_000L, 0, EventPhase.BOUNDARY, "entry")
        queue.schedule(7_000L, 0, EventPhase.CONDITION, "green")
        var signalGreen = false
        val decisions = mutableListOf<String>()
        generateSequence { queue.popNext() }.forEach { event ->
            when (event.payload) {
                "green" -> signalGreen = true
                "entry" -> decisions.add(if (signalGreen) "allowed" else "waiting")
            }
        }
        assertEquals(listOf("allowed"), decisions)
    }

    // C05: 横断中に赤になっても人は通過を続け、車は競合領域が空くまで待つ。空いたら車は進入できる
    @Test
    fun c05CarWaitsUntilPedestriansClearConflictZone() {
        val sidewalk = Segment(SegmentId(1L), 10_000L, capacity = 50)
        val crosswalk = Segment(SegmentId(2L), 12_000L, capacity = 20)
        val roadR = Segment(SegmentId(3L), 30_000L, capacity = 10)
        val roadS = Segment(SegmentId(4L), 30_000L, capacity = 10)
        val zone = ConflictZoneId(1L)
        val walk = Boundary(BoundaryId(10L), sidewalk.id, crosswalk.id, zone)
        val car = Boundary(BoundaryId(12L), roadR.id, roadS.id, zone)
        val graph = TrafficGraph.create(listOf(sidewalk, crosswalk, roadR, roadS), listOf(walk, car), setOf(zone))
        val ledger = CapacityLedger(graph)
        // 歩行者5人が青のうちに横断に入る
        ledger.admit(walk, 5)
        // 横断中に信号が赤になっても、既に入った人は占有を保つ（再判定しない）
        assertEquals(5, 20 - ledger.freeSlots(crosswalk.id))
        // 車の進入は競合領域が占有中なので待機する
        val carPlacement = mapOf(EntityId(100L) to EntityPlacement(roadR.id, MoveState.WAITING_AT_BOUNDARY, 0L))
        val blocked = BoundaryResolver().decide(
            MoveRequest(1L, setOf(EntityId(100L)), car, 7_000L, 0L), carPlacement, ledger, signalGreen = true,
        )
        assertEquals(WaitReason.CONFLICT_ZONE_BUSY, blocked.waiting[EntityId(100L)])
        // 歩行者が渡り終えて退出すると、車は進入できる
        ledger.leave(crosswalk.id, zone, 5)
        val cleared = BoundaryResolver().decide(
            MoveRequest(2L, setOf(EntityId(100L)), car, 9_000L, 0L), carPlacement, ledger, signalGreen = true,
        )
        assertEquals(setOf(EntityId(100L)), cleared.allowed)
        assertFalse(cleared.waiting.containsKey(EntityId(100L)))
    }

    // C06: t=2 で12秒到着予測を8秒へ短縮する。条件変更時に位置を再アンカーし、早いイベントを予約する
    @Test
    fun c06SpeedUpReanchorsArrival() {
        val queue = EventQueue()
        val scheduler = ArrivalScheduler(queue)
        val id = EntityId(1L)
        // 18000mm を 1500mm/s で進む（到達12秒）
        scheduler.start(id, TravelPrediction(18_000L, 0L, 0L, 1_500L))
        // t=2s で 2500mm/s に変える。残り15000mm は6秒なので到達は8秒
        assertEquals(8_000L, scheduler.reanchor(id, 2_000L, 2_500L))
        assertEquals(id to 8_000L, scheduler.popNextArrival())
    }

    // C07: t=2 で8秒到着予測を12秒へ延長する。旧イベントを失効させ、誤到着させない
    @Test
    fun c07SlowDownInvalidatesOldArrival() {
        val queue = EventQueue()
        val scheduler = ArrivalScheduler(queue)
        val id = EntityId(1L)
        // 12000mm を 1500mm/s で進む（到達8秒）
        scheduler.start(id, TravelPrediction(12_000L, 0L, 0L, 1_500L))
        // t=2s で 900mm/s に変える。残り9000mm は10秒なので到達は12秒。旧8秒の予約は発火しない
        assertEquals(12_000L, scheduler.reanchor(id, 2_000L, 900L))
        assertEquals(id to 12_000L, scheduler.popNextArrival())
        assertEquals(null, scheduler.popNextArrival())
    }

    // C08: 交差点を閉鎖・迂回する。閉鎖経路の旧予約を採用せず、IDが消えない
    @Test
    @Disabled("未実装: 経路の版（routeRevision）と経路再探索（RoutePlanner）")
    fun c08ClosureDropsOldRouteButKeepsIds() {}

    // C09: カメラ0回と100回で同じ入力を実行し、正規状態のハッシュと最終到着が一致する（縮小版は VisibilitySeparationTest で確認済み）
    @Test
    @Disabled("縮小版は VisibilitySeparationTest で実施済み。最終到着（予測）を含む本来の条件は C06〜C08 の実装後に確認する")
    fun c09CameraDoesNotChangeLogicalResult() {}

    // C10: 同時刻のイベント中に停止・保存・ロードしても、完了した境界から同じ順序・状態で再開する
    @Test
    @Disabled("未実装: 状態の直列化と復元（#59 再現性/保存の基礎）")
    fun c10SaveAndLoadResumesIdentically() {}

    // 要求を作る補助（ID集合と境界から一回分の要求を作る）
    private fun request(requestId: Long, ids: Set<EntityId>, boundary: Boundary): MoveRequest =
        MoveRequest(requestId, ids, boundary, requestedAtMs = 0L, expectedRevision = 0L)
}
