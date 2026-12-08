package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/*
{
  "責務": { "SchoolClosureTest": "改修で閉鎖した学校の在学が残り、閉鎖中は新しい入学が止まり、改修の完了で枠が戻ることを確かめる" },
  "処理": ["閉鎖の間は枠が減り、在学は残ることを確かめる", "閉鎖の間は新しい入学が止まることを確かめる", "完了で枠が戻ることを確かめる"],
  "補足": ["閉鎖は改修（RENOVATING）として表す。在学を追い出さないのは、枠の同期が例外を投げない仕様による"]
}
*/
final class SchoolClosureTest {

    /*
    {
      "責務": { "ClosureFixture": "定員30と10の二つの学校を完成させた都市と、在学の台帳を用意する" },
      "フィールド": {
        "parts": "都市の部品",
        "ledger": "在学の台帳（枠は学校の定員の合計）",
        "runner": "時刻を進める役（在学の台帳を接続）"
      },
      "処理": ["敷地と学校を置き、十時に完成させる", "在学の台帳と時刻の進行を接続する"]
    }
    */
    private final class ClosureFixture {
        val parts = WorldParts.empty(SimulationClock(), GroupRegistry(), EventQueue(), TerrainGrid(30, 20, emptySet()))
        val ledger = EducationLedger(schoolSeats = 0L)
        val runner: WorldStepRunner

        init {
            parts.layout.placeRoad(CellPos(0, 5), CellPos(20, 5))
            parts.layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
            parts.layout.placePlot(PlotId(2L), PlotRect(CellPos(7, 6), 2, 2))
            parts.zoning.setZone(PlotId(1L), ZoneUse.SCHOOL)
            parts.zoning.setZone(PlotId(2L), ZoneUse.SCHOOL)
            parts.lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.SCHOOL, 0L, 10L, 30)
            parts.lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.SCHOOL, 0L, 10L, 10)
            runner = WorldStepRunner(parts, NotificationLog(10), null, 1_000L, education = ledger)
            runner.advanceTo(10L)
        }

        /*
        {
          "責務": { "enrollFrom": "住民の番号 start から順に在学を試し、入った人数を返す（枠が埋まったら止まる）" },
          "引数": { "limit": "試す人数の上限", "start": "最初の住民の番号" },
          "戻り値": { "count": "入った人数" }
        }
        */
        fun enrollFrom(limit: Int, start: Int): Int {
            var count = 0
            for (i in start until start + limit) {
                if (!ledger.enroll(CitizenId(i.toLong()), 10L, higher = false)) break
                count++
            }
            return count
        }
    }

    /*
    {
      "責務": { "enrolledStayWhileSchoolIsClosed": "改修で閉鎖した学校の在学は、枠が減っても残ることを確かめる" },
      "処理": ["定員30の学校に三十人入れる", "改修を始め、在学が三十人のまま残ることを確かめる"],
      "補足": ["枠は定員10の学校だけになる"]
    }
    */
    @Test
    fun enrolledStayWhileSchoolIsClosed() {
        val fixture = ClosureFixture()
        assertEquals(40, fixture.enrollFrom(100, start = 1))
        fixture.parts.lifecycle.beginRenovation(BuildingId(1L), 10L, 20L)
        fixture.runner.advanceTo(11L)
        assertEquals(40, fixture.ledger.enrolledCount())
    }

    /*
    {
      "責務": { "admissionStopsWhileClosed": "閉鎖の間は新しい入学が止まり、枠の残りがあっても、閉鎖中の学校の分は増えないことを確かめる" },
      "処理": ["十人入れてから改修を始める", "枠が十に縮み、在学の十人で埋まるので一人も入らないことを確かめる"],
      "補足": ["枠が同期されていなければ、四十の枠で入れてしまうので、この検査で枠の縮みを確かめられる"]
    }
    */
    @Test
    fun admissionStopsWhileClosed() {
        val fixture = ClosureFixture()
        assertEquals(10, fixture.enrollFrom(10, start = 1))
        fixture.parts.lifecycle.beginRenovation(BuildingId(1L), 10L, 20L)
        fixture.runner.advanceTo(11L)
        assertEquals(0, fixture.enrollFrom(5, start = 11))
    }

    /*
    {
      "責務": { "seatsReturnWhenRenovationEnds": "改修が終わると学校が稼働に戻り、枠が定員の合計に戻ることを確かめる" },
      "処理": ["改修を始め、完了の時刻を過ぎて進める", "完了後に、閉鎖の分の枠が戻って入学できることを確かめる"],
      "補足": ["改修は時刻 10 から 20 ミリ秒。完了の時刻 30 で稼働に戻る"]
    }
    */
    @Test
    fun seatsReturnWhenRenovationEnds() {
        val fixture = ClosureFixture()
        fixture.parts.lifecycle.beginRenovation(BuildingId(1L), 10L, 20L)
        fixture.runner.advanceTo(30L)
        assertEquals(BuildingState.OPERATING, fixture.parts.lifecycle.buildingOf(BuildingId(1L))?.state)
        // 枠は四十人に戻るので、四十人まで入れる
        assertEquals(40, fixture.enrollFrom(100, start = 1))
    }
}
