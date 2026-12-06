package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/*
{
  "責務": { "SchoolUseTest": "学校の用途が勤務先・事業税の対象から外れ、稼働中の定員だけが在学の枠になることを確認する" },
  "処理": ["学校と店舗を完成させ、勤務先・枠・税の結果を調べる"]
}
*/
final class SchoolUseTest {

    /*
    {
      "責務": { "world": "敷地1に学校、敷地2に店舗を置き、建設を完了まで進めたライフサイクルを作る（テストの準備）" },
      "戻り値": { "lifecycle": "完成済みの建物の台帳", "queue": "残りの予定" }
    }
    */
    private fun world(): Pair<BuildingLifecycle, EventQueue> {
        val layout = CityLayout(TerrainGrid(30, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(20, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        layout.placePlot(PlotId(2L), PlotRect(CellPos(7, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.SCHOOL)
        zoning.setZone(PlotId(2L), ZoneUse.COMMERCIAL)
        val queue = EventQueue()
        val lifecycle = BuildingLifecycle(queue, layout, zoning, SimulationClock(), 1_000L)
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.SCHOOL, 0L, 10L, 30)
        lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.COMMERCIAL, 0L, 10L, 0)
        while (true) {
            val event = queue.popNext() ?: break
            lifecycle.handleEvent(event)
        }
        return lifecycle to queue
    }

    /*
    {
      "責務": { "schoolProvidesNoJobs": "学校は勤務先の空きを作らず、店舗だけが雇用の空きを持つことを確認する" }
    }
    */
    @Test
    fun schoolProvidesNoJobs() {
        val (lifecycle, _) = world()
        val employment = EmploymentRegistry(lifecycle, jobsPerBuilding = 2)
        assertEquals(2, employment.vacantJobs())
        assertEquals(0, employment.vacantJobsAt(BuildingId(1L)))
    }

    /*
    {
      "責務": { "seatsCountOnlyOperatingSchools": "稼働中の学校の定員だけが在学の枠になり、建設中の学校は数えないことを確認する" }
    }
    */
    @Test
    fun seatsCountOnlyOperatingSchools() {
        val clock = SimulationClock()
        val queue = EventQueue()
        val layout = CityLayout(TerrainGrid(30, 20, emptySet()))
        layout.placeRoad(CellPos(0, 5), CellPos(20, 5))
        layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
        val zoning = ZoningMap()
        zoning.setZone(PlotId(1L), ZoneUse.SCHOOL)
        val lifecycle = BuildingLifecycle(queue, layout, zoning, clock, 1_000L)
        lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.SCHOOL, 0L, 10L, 30)
        assertEquals(0L, SchoolSeats(lifecycle).count())
        val event = queue.popNext() ?: error("完成の予定がありません")
        lifecycle.handleEvent(event)
        assertEquals(30L, SchoolSeats(lifecycle).count())
    }

    /*
    {
      "責務": { "schoolIsNotTaxedAsBusiness": "学校は事業税の対象にならず、店舗の分だけ事業税が入ることを確認する" }
    }
    */
    @Test
    fun schoolIsNotTaxedAsBusiness() {
        val (lifecycle, _) = world()
        val treasury = Treasury(0L)
        // 税率は住民0、事業1建物あたり10。学校は事業として数えられないので、店舗の1棟分の10だけ入る
        FiscalPeriod(lifecycle, treasury, taxPerResident = 0L, businessTaxPerBuilding = 10L).apply(1L)
        assertEquals(10L, treasury.balance())
    }
}
