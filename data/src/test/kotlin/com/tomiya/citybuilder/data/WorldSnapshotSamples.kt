package com.tomiya.citybuilder.data

import com.tomiya.citybuilder.shared.ArrivalRecord
import com.tomiya.citybuilder.shared.StockRecord
import com.tomiya.citybuilder.shared.WaitRecord
import com.tomiya.citybuilder.shared.PlacementRecord
import com.tomiya.citybuilder.shared.OccupancyRecord
import com.tomiya.citybuilder.shared.ZoneFlowRecord
import com.tomiya.citybuilder.shared.EnteredRecord
import com.tomiya.citybuilder.shared.EnrolledRecord
import com.tomiya.citybuilder.shared.EducationRecord
import com.tomiya.citybuilder.shared.GrowthRecord
import com.tomiya.citybuilder.shared.KnownWorkerRecord
import com.tomiya.citybuilder.shared.SeekingRecord
import com.tomiya.citybuilder.shared.TransitRecord
import com.tomiya.citybuilder.shared.BuildingRecord
import com.tomiya.citybuilder.shared.CellRecord
import com.tomiya.citybuilder.shared.EntityRecord
import com.tomiya.citybuilder.shared.EventRecord
import com.tomiya.citybuilder.shared.HouseholdRecord
import com.tomiya.citybuilder.shared.PlotRecord
import com.tomiya.citybuilder.shared.RouteRecord
import com.tomiya.citybuilder.shared.WorldSnapshot
import com.tomiya.citybuilder.shared.WorkplaceRecord
import com.tomiya.citybuilder.shared.ZoneRecord

// テスト用の保存値の見本（すべての項目に値を入れ、空の列・経路なしも含める）
object WorldSnapshotSamples {

    // 時刻を指定して、全項目の入った保存値を作る
    fun full(tick: Long = 3_000L): WorldSnapshot = WorldSnapshot(
        tick = tick,
        entities = listOf(EntityRecord(1L, 2L, 0L, 1L), EntityRecord(2L, 3L, 0L, 1L)),
        nextSequence = 9L,
        lastPopped = EventRecord(3_000L, 0, 30, 6L, 0, 200L),
        instantPopCount = 2,
        events = listOf(
            EventRecord(4_000L, 0, 10, 4L, 0, 9L),
            EventRecord(5_000L, 0, 1, 7L, 1, 1L),
            EventRecord(6_000L, 0, 30, 8L, 2, 1L),
        ),
        terrainWidth = 20,
        terrainHeight = 20,
        water = listOf(CellRecord(10, 2), CellRecord(11, 2)),
        roadsHorizontal = listOf(CellRecord(0, 5), CellRecord(1, 5), CellRecord(2, 5)),
        roadsVertical = listOf(CellRecord(2, 4)),
        plots = listOf(PlotRecord(1L, 3, 6, 2, 2), PlotRecord(2L, 7, 6, 2, 2)),
        zones = listOf(ZoneRecord(1L, 0), ZoneRecord(2L, 1)),
        buildings = listOf(
            BuildingRecord(1L, 1L, 0, 1, 6_000L, 2, listOf(7L), 0L),
            BuildingRecord(2L, 2L, 1, 0, 9_000L, 0, emptyList(), 0L),
        ),
        usedBuildingIds = listOf(1L, 2L),
        arrivals = listOf(ArrivalRecord(1L, 10_000L, 0L, 2_000_000L, 1_000L, 7L)),
        routes = listOf(
            RouteRecord(1L, 4L, 0L, listOf(1L, 2L)),
            RouteRecord(2L, 4L, 2L, null),
        ),
        closedBoundaries = listOf(2L),
        occupancy = listOf(OccupancyRecord(2L, 1L, 2), OccupancyRecord(3L, -1L, 1)),
        zoneFlows = listOf(ZoneFlowRecord(1L, 1L)),
        households = listOf(HouseholdRecord(1L, listOf(7L, 8L)), HouseholdRecord(2L, emptyList())),
        workplaces = listOf(WorkplaceRecord(7L, 1L)),
        stock = listOf(StockRecord(1L, "FOOD", 4L)),
        transit = listOf(TransitRecord("DAILY_GOODS", 2L)),
        waiting = listOf(WaitRecord(1L, 7L, 2L, 100L, 100L), WaitRecord(1L, 8L, 2L, 150L, 100L)),
        trafficPlacements = listOf(PlacementRecord(7L, 1L, 1, 3L), PlacementRecord(9L, 2L, 0, 0L)),
        trafficOccupancy = listOf(OccupancyRecord(2L, -1L, 1)),
        trafficFlows = listOf(ZoneFlowRecord(4L, 10L)),
        trafficEntered = listOf(EnteredRecord(9L, 4L)),
        enrolled = listOf(EnrolledRecord(11L, 500L, 1)),
        education = listOf(EducationRecord(12L, 2)),
        growth = listOf(GrowthRecord(13L, 2, 1)),
        reassignKnown = listOf(KnownWorkerRecord(14L, 1L)),
        seeking = listOf(SeekingRecord(15L)),
        abandonAfterMs = 86_400_000L,
        treasuryBalance = 900L,
    )
}
