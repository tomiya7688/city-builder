package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.WorkplaceRecord
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 勤務先の割り当てが、保存と復元で同じ形に戻り、撤去中の勤務先の記録を残さないことを確認する
final class EmploymentSnapshotTest {

    // 稼働中の事務所への勤務が保存され、復元後も同じ勤務先と雇用の空きに戻ることを確認する
    @Test
    fun workplacesSurviveSaveAndRestore() {
        val parts = WorldParts.empty(SimulationClock(), GroupRegistry(), EventQueue(), TerrainGrid(20, 20, emptySet()))
        parts.layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        parts.layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        parts.zoning.setZone(PlotId(1L), ZoneUse.OFFICE)
        parts.lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.OFFICE, 0L, 10L, 0)
        // 時計も進めて完成させる（直接取り出すと時刻の整合が合わない）
        WorldStepRunner(parts, NotificationLog(1), null, 1_000L).advanceTo(10L)
        val employment = EmploymentRegistry(parts.lifecycle, 2)
        employment.assign(CitizenId(7L), BuildingId(1L))
        val snapshot = WorldSnapshotter().capture(parts, employment)
        assertEquals(listOf(WorkplaceRecord(7L, 1L)), snapshot.workplaces)
        val graph = TrafficGraph.create(emptyList(), emptyList(), emptySet())
        val restored = WorldSnapshotter().restore(snapshot, graph)
        val restoredEmployment = WorldSnapshotter().restoreEmployment(snapshot, restored, 2)
        assertEquals(BuildingId(1L), restoredEmployment.workplaceOf(CitizenId(7L)))
        assertEquals(1, restoredEmployment.vacantJobs())
    }

    // 撤去中の勤務先の記録は保存に含まれないことを確認する
    @Test
    fun demolishingWorkplaceIsNotSaved() {
        val parts = WorldParts.empty(SimulationClock(), GroupRegistry(), EventQueue(), TerrainGrid(20, 20, emptySet()))
        parts.layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        parts.layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        parts.zoning.setZone(PlotId(1L), ZoneUse.OFFICE)
        parts.lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.OFFICE, 0L, 10L, 0)
        // 時計も進めて完成させる（直接取り出すと時刻の整合が合わない）
        WorldStepRunner(parts, NotificationLog(1), null, 1_000L).advanceTo(10L)
        val employment = EmploymentRegistry(parts.lifecycle, 2)
        employment.assign(CitizenId(7L), BuildingId(1L))
        parts.lifecycle.beginDemolition(BuildingId(1L))
        assertEquals(emptyList<WorkplaceRecord>(), WorldSnapshotter().capture(parts, employment).workplaces)
    }

    // 雇用の空きを超える勤務者の保存は、復元で拒否されることを確認する
    @Test
    fun restoreRejectsMoreWorkersThanJobs() {
        val parts = WorldParts.empty(SimulationClock(), GroupRegistry(), EventQueue(), TerrainGrid(20, 20, emptySet()))
        parts.layout.placeRoad(CellPos(0, 5), CellPos(10, 5))
        parts.layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        parts.zoning.setZone(PlotId(1L), ZoneUse.OFFICE)
        parts.lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.OFFICE, 0L, 10L, 0)
        // 時計も進めて完成させる（直接取り出すと時刻の整合が合わない）
        WorldStepRunner(parts, NotificationLog(1), null, 1_000L).advanceTo(10L)
        val employment = EmploymentRegistry(parts.lifecycle, 1)
        employment.assign(CitizenId(7L), BuildingId(1L))
        val snapshot = WorldSnapshotter().capture(parts, employment)
        val graph = TrafficGraph.create(emptyList(), emptyList(), emptySet())
        val restored = WorldSnapshotter().restore(snapshot, graph)
        // 雇用数を0にして復元すると、勤務先の雇用の空きが無いので拒否される
        assertThrows(IllegalArgumentException::class.java) { WorldSnapshotter().restoreEmployment(snapshot, restored, 0) }
    }
}
