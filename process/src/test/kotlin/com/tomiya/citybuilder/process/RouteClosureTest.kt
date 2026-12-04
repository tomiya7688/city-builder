package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 経路探索と境界の閉鎖・解除（再探索・次の境界の決定・IDの保存）を確認する（TRAFFIC_VERTICAL_SLICE §1・§2、検証計画 C08）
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
        assertNull(planner.plan(graph, x.id, b.id, setOf(b2.id)))
        assertEquals(emptyList<Boundary>(), planner.plan(graph, a.id, a.id, emptySet()))
    }

    // 閉鎖で、影響を受けた個体だけが作り直される。迂回できる個体は迂回し、できない個体はIDを残す
    @Test
    fun closureReroutesOrStrandsOnlyAffectedEntities() {
        val registry = GroupRegistry()
        val table = TripRouteTable()
        (1L..10L).forEach { id ->
            registry.register(EntityId(id), GroupKey(a.id.raw, b1.id.raw, 0L))
            table.assign(EntityId(id), TripRoute(b.id, 0L, listOf(b1, b2)))
        }
        (11L..15L).forEach { id ->
            registry.register(EntityId(id), GroupKey(x.id.raw, b2.id.raw, 0L))
            table.assign(EntityId(id), TripRoute(b.id, 0L, listOf(b2)))
        }
        val result = table.close(b2, graph, registry)
        assertEquals((1L..10L).map { EntityId(it) }.toSet(), result.rerouted)
        assertEquals((11L..15L).map { EntityId(it) }.toSet(), result.stranded)
        assertEquals(listOf(b3, b4), table.routeOf(EntityId(1L))?.boundaries)
        assertEquals(1L, table.routeOf(EntityId(1L))?.revision)
        assertNull(table.routeOf(EntityId(11L))?.boundaries)
        assertEquals(15, registry.allIds().size)
        assertTrue(registry.isConsistent())
    }

    // 到着の後で次の境界を決める。閉鎖された先へは進まず、迂回の境界が次になることを確認する
    @Test
    fun nextBoundaryFollowsTheCurrentRoute() {
        val registry = GroupRegistry()
        val table = TripRouteTable()
        registry.register(EntityId(1L), GroupKey(a.id.raw, b1.id.raw, 0L))
        table.assign(EntityId(1L), TripRoute(b.id, 0L, listOf(b1, b2)))
        assertEquals(b1, table.nextBoundary(EntityId(1L)))
        table.close(b2, graph, registry)
        assertEquals(b3, table.nextBoundary(EntityId(1L)))
    }

    // 閉鎖後の経路なしの個体は、次の境界が無い（着いても進めない）ことを確認する
    @Test
    fun strandedEntityHasNoNextBoundary() {
        val registry = GroupRegistry()
        val table = TripRouteTable()
        registry.register(EntityId(1L), GroupKey(x.id.raw, b2.id.raw, 0L))
        table.assign(EntityId(1L), TripRoute(b.id, 0L, listOf(b2)))
        table.close(b2, graph, registry)
        assertNull(table.nextBoundary(EntityId(1L)))
    }

    // 閉鎖済みの境界をもう一度閉じると拒否されることを確認する
    @Test
    fun rejectsClosingTheSameBoundaryTwice() {
        val registry = GroupRegistry()
        val table = TripRouteTable()
        table.close(b2, graph, registry)
        assertThrows(IllegalArgumentException::class.java) { table.close(b2, graph, registry) }
    }

    // 閉鎖の解除で、経路なしだった個体が元の経路を取り戻し、閉鎖中でない境界の解除は拒否されることを確認する
    @Test
    fun reopenRecoversStrandedEntities() {
        val registry = GroupRegistry()
        val table = TripRouteTable()
        registry.register(EntityId(1L), GroupKey(x.id.raw, b2.id.raw, 0L))
        table.assign(EntityId(1L), TripRoute(b.id, 0L, listOf(b2)))
        table.close(b2, graph, registry)
        assertNull(table.routeOf(EntityId(1L))?.boundaries)
        val reopened = table.reopen(b2.id, graph, registry)
        assertEquals(setOf(EntityId(1L)), reopened.recovered)
        assertTrue(reopened.stillStranded.isEmpty())
        assertEquals(listOf(b2), table.routeOf(EntityId(1L))?.boundaries)
        assertEquals(2L, table.routeOf(EntityId(1L))?.revision)
        assertThrows(IllegalArgumentException::class.java) { table.reopen(b2.id, graph, registry) }
    }

    // 別の境界が閉じたままでも、解除した境界の先に行ける個体は経路を取り戻すことを確認する
    @Test
    fun reopenRecoversWhenAnotherBoundaryStaysClosed() {
        val registry = GroupRegistry()
        val table = TripRouteTable()
        registry.register(EntityId(1L), GroupKey(x.id.raw, b2.id.raw, 0L))
        table.assign(EntityId(1L), TripRoute(b.id, 0L, listOf(b2)))
        table.close(b2, graph, registry)
        table.close(b1, graph, registry)
        val reopened = table.reopen(b2.id, graph, registry)
        assertEquals(setOf(EntityId(1L)), reopened.recovered)
    }

    // 閉鎖の途中で正規状態に無い個体があれば、何も変えずに失敗することを確認する
    @Test
    fun closureFailsWithoutChangingAnythingWhenAnEntityIsMissing() {
        val registry = GroupRegistry()
        val table = TripRouteTable()
        registry.register(EntityId(1L), GroupKey(a.id.raw, b1.id.raw, 0L))
        table.assign(EntityId(1L), TripRoute(b.id, 0L, listOf(b1, b2)))
        // 経路だけあり、正規状態に無い個体
        table.assign(EntityId(2L), TripRoute(b.id, 0L, listOf(b2)))
        assertThrows(IllegalStateException::class.java) { table.close(b2, graph, registry) }
        assertEquals(listOf(b1, b2), table.routeOf(EntityId(1L))?.boundaries)
        assertEquals(emptySet<BoundaryId>(), table.closedBoundaries())
    }

    // 通過した境界は経路から外れ、次の境界が一つ先になることを確認する
    @Test
    fun passingBoundaryAdvancesRoute() {
        val registry = GroupRegistry()
        val table = TripRouteTable()
        registry.register(EntityId(1L), GroupKey(a.id.raw, b1.id.raw, 0L))
        table.assign(EntityId(1L), TripRoute(b.id, 0L, listOf(b1, b2)))
        table.passBoundary(EntityId(1L), b1)
        assertEquals(b2, table.nextBoundary(EntityId(1L)))
        // 先頭でない境界は通過として扱えない
        assertThrows(IllegalArgumentException::class.java) { table.passBoundary(EntityId(1L), b1) }
    }
}
