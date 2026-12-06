package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.KnownWorkerRecord
import com.tomiya.citybuilder.shared.SeekingRecord
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 求職中の住民と前回の勤務者を保存して戻すと、同じ状態になり、戻した直後の同期が同じ結果になることを確認する
final class WorkplaceReassignmentPersistenceTest {

    // 敷地1〜3に事務所を用意し、稼働するまでイベントを進める
    private fun lifecycle(): BuildingLifecycle {
        val layout = CityLayout(TerrainGrid(30, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(20, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        layout.placePlot(PlotId(2L), PlotRect(CellPos(7, 6), 2, 2))
        layout.placePlot(PlotId(3L), PlotRect(CellPos(11, 6), 2, 2))
        val zoning = ZoningMap()
        listOf(1L, 2L, 3L).forEach { zoning.setZone(PlotId(it), ZoneUse.OFFICE) }
        val queue = EventQueue()
        return BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L).also { lc ->
            lc.start(BuildingId(1L), PlotId(1L), ZoneUse.OFFICE, 0L, 10L, 0)
            lc.start(BuildingId(2L), PlotId(2L), ZoneUse.OFFICE, 0L, 10L, 0)
            lc.start(BuildingId(3L), PlotId(3L), ZoneUse.OFFICE, 0L, 10L, 0)
            while (true) {
                val event = queue.popNext() ?: break
                lc.handleEvent(event)
            }
        }
    }

    // 撤去で求職中になった住民を保存して戻すと、状態が一致し、次の同期の結果も一致することを確認する
    @Test
    fun seekingAndKnownSurviveRoundTrip() {
        val lc = lifecycle()
        val employment = EmploymentRegistry(lc, jobsPerBuilding = 1)
        val reassignment = WorkplaceReassignment(employment, lc)
        employment.assign(CitizenId(5L), BuildingId(1L))
        employment.assign(CitizenId(6L), BuildingId(2L))
        employment.assign(CitizenId(8L), BuildingId(3L))
        reassignment.sync()
        lc.beginDemolition(BuildingId(1L))
        lc.finishDemolition(BuildingId(1L))
        reassignment.sync()
        val parts = WorldParts.empty(SimulationClock(), GroupRegistry(), EventQueue(), TerrainGrid(20, 20, emptySet()))
        val snapshot = WorldSnapshotter().capture(parts, reassignment = reassignment)
        assertEquals(listOf(SeekingRecord(5L)), snapshot.seeking)
        assertEquals(listOf(KnownWorkerRecord(6L, 2L), KnownWorkerRecord(8L, 3L)), snapshot.reassignKnown)
        val restoredEmployment = EmploymentRegistry(lc, jobsPerBuilding = 1)
        restoredEmployment.assign(CitizenId(6L), BuildingId(2L))
        restoredEmployment.assign(CitizenId(8L), BuildingId(3L))
        val restored = WorldSnapshotter().restoreReassignment(snapshot, restoredEmployment, lc)
        assertEquals(reassignment.exportState(), restored.exportState())
        // 空きを作ってから同期すると、戻した側も元と同じ再配属になる
        employment.leave(CitizenId(6L))
        restoredEmployment.leave(CitizenId(6L))
        val original = reassignment.sync()
        val copy = restored.sync()
        assertEquals(original.lost, copy.lost)
        assertEquals(original.reassigned, copy.reassigned)
        assertEquals(original.seeking, copy.seeking)
    }

    // 同じ住民が求職中と前回の勤務者の両方にある保存、または住民IDが重複する保存は拒否されることを確認する
    @Test
    fun invalidRowsAreRejected() {
        val lc = lifecycle()
        val employment = EmploymentRegistry(lc, jobsPerBuilding = 1)
        val base = WorldSnapshotter().capture(
            WorldParts.empty(SimulationClock(), GroupRegistry(), EventQueue(), TerrainGrid(20, 20, emptySet())),
        )
        val both = base.copy(reassignKnown = listOf(KnownWorkerRecord(5L, 1L)), seeking = listOf(SeekingRecord(5L)))
        assertThrows(IllegalArgumentException::class.java) {
            WorldSnapshotter().restoreReassignment(both, employment, lc)
        }
        val duplicate = base.copy(reassignKnown = emptyList(), seeking = listOf(SeekingRecord(7L), SeekingRecord(7L)))
        assertThrows(IllegalArgumentException::class.java) {
            WorldSnapshotter().restoreReassignment(duplicate, employment, lc)
        }
    }
}
