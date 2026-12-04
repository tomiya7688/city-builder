package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 経路探索と境界の閉鎖（再探索・予約の取消し・IDの保存）を確認する（TRAFFIC_VERTICAL_SLICE §1・§2、検証計画 C08）
final class RouteClosureTest {

    private val a = Segment(SegmentId(1L), 10_000L, capacity = 50)
    private val x = Segment(SegmentId(2L), 12_000L, capacity = 20)
    private val y = Segment(SegmentId(3L), 12_000L, capacity = 20)
    private val b = Segment(SegmentId(4L), 10_000L, capacity = 50)
    private val b1 = Boundary(BoundaryId(1L), a.id, x.id, null) // A→X
    private val b2 = Boundary(BoundaryId(2L), x.id, b.id, null) // X→B（閉鎖する）
    private val b3 = Boundary(BoundaryId(3L), a.id, y.id, null) // A→Y（迂回）
    private val b4 = Boundary(BoundaryId(4L), y.id, b.id, null) // Y→B
    private val graph = TrafficGraph.create(listOf(a, x, y, b), listOf(b1, b2, b3, b4), emptySet())

    // 最短の経路（境界数）が求まり、閉鎖した境界は使わないことを確認する
    @Test
    fun plansShortestRouteAvoidingClosedBoundaries() {
        val planner = RoutePlanner()
        assertEquals(listOf(b1, b2), planner.plan(graph, a.id, b.id, emptySet()))
        assertEquals(listOf(b3, b4), planner.plan(graph, a.id, b.id, setOf(b2.id)))
        // 閉鎖で行けなくなれば null
        assertNull(planner.plan(graph, x.id, b.id, setOf(b2.id)))
        // 同じ区間は空の経路
        assertEquals(emptyList<Boundary>(), planner.plan(graph, a.id, a.id, emptySet()))
    }

    // 閉鎖で、影響を受けた個体だけが再探索される。迂回できる個体は迂回し、できない個体はIDを残して待機する
    @Test
    fun closureReroutesOrStrandsOnlyAffectedEntities() {
        val registry = GroupRegistry()
        val scheduler = ArrivalScheduler(EventQueue())
        val table = TripRouteTable()
        // Aにいる10人は A→X→B を通る。Xにいる5人は X→B を通る
        (1L..10L).forEach { id ->
            registry.register(EntityId(id), GroupKey(a.id.raw, b1.id.raw, 0L))
            table.assign(EntityId(id), TripRoute(b.id, 0L, listOf(b1, b2)))
            scheduler.start(EntityId(id), TravelPrediction(a.lengthMm, 0L, 0L, 1_000L))
        }
        (11L..15L).forEach { id ->
            registry.register(EntityId(id), GroupKey(x.id.raw, b2.id.raw, 0L))
            table.assign(EntityId(id), TripRoute(b.id, 0L, listOf(b2)))
            scheduler.start(EntityId(id), TravelPrediction(x.lengthMm, 0L, 0L, 1_000L))
        }
        val result = table.close(b2, graph, registry, scheduler)
        // Aの10人は迂回し、Xの5人は経路なしで残る
        assertEquals((1L..10L).map { EntityId(it) }.toSet(), result.rerouted)
        assertEquals((11L..15L).map { EntityId(it) }.toSet(), result.stranded)
        // 影響を受けた15人の旧い予約は全て取り消され、取り出されない
        assertEquals(15, result.cancelled.size)
        assertNull(scheduler.popNextArrival())
        // 経路は閉鎖を避け、版が1増えている
        assertEquals(listOf(b3, b4), table.routeOf(EntityId(1L))?.boundaries)
        assertEquals(1L, table.routeOf(EntityId(1L))?.revision)
        assertNull(table.routeOf(EntityId(11L))?.boundaries)
        // 閉鎖でIDは消えない
        assertEquals(15, registry.allIds().size)
        assertTrue(registry.isConsistent())
    }

    // 閉鎖済みの境界をもう一度閉じると拒否されることを確認する
    @Test
    fun rejectsClosingTheSameBoundaryTwice() {
        val registry = GroupRegistry()
        val scheduler = ArrivalScheduler(EventQueue())
        val table = TripRouteTable()
        table.close(b2, graph, registry, scheduler)
        assertThrows(IllegalArgumentException::class.java) { table.close(b2, graph, registry, scheduler) }
    }
    // 閉鎖を解除すると、経路なしだった個体が元の経路を取り戻し、解除できない個体は経路なしのままになることを確認する
    @Test
    fun reopenRecoversStrandedEntities() {
        val registry = GroupRegistry()
        val scheduler = ArrivalScheduler(EventQueue())
        val table = TripRouteTable()
        // Xの個体は閉鎖で経路を失う。Aの個体は迂回する
        registry.register(EntityId(1L), GroupKey(x.id.raw, b2.id.raw, 0L))
        table.assign(EntityId(1L), TripRoute(b.id, 0L, listOf(b2)))
        table.close(b2, graph, registry, scheduler)
        assertNull(table.routeOf(EntityId(1L))?.boundaries)
        val reopened = table.reopen(b2.id, graph, registry)
        assertEquals(setOf(EntityId(1L)), reopened.recovered)
        assertTrue(reopened.stillStranded.isEmpty())
        assertEquals(listOf(b2), table.routeOf(EntityId(1L))?.boundaries)
        assertEquals(2L, table.routeOf(EntityId(1L))?.revision)
        // 閉鎖中でない境界の解除は拒否される
        assertThrows(IllegalArgumentException::class.java) { table.reopen(b2.id, graph, registry) }
    }

    // 別の境界が閉じたままでも、解除した境界の先に行ける個体は経路を取り戻すことを確認する
    @Test
    fun reopenRecoversWhenAnotherBoundaryStaysClosed() {
        val registry = GroupRegistry()
        val scheduler = ArrivalScheduler(EventQueue())
        val table = TripRouteTable()
        registry.register(EntityId(1L), GroupKey(x.id.raw, b2.id.raw, 0L))
        table.assign(EntityId(1L), TripRoute(b.id, 0L, listOf(b2)))
        table.close(b2, graph, registry, scheduler)
        // 別の境界（Xを出る唯一の境界）は閉じたまま、他の境界を閉じておく
        table.close(b1, graph, registry, scheduler)
        val reopened = table.reopen(b2.id, graph, registry)
        // Xの個体は、X→Bが再び開いても、他に出口がないので経路を取り戻す
        assertEquals(setOf(EntityId(1L)), reopened.recovered)
    }
}
