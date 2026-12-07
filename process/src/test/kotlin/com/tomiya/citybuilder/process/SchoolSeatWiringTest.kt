package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 学校の枠が稼働中の定員に同期し、在学が残る枠を超える撤去が拒否されることを確かめる
final class SchoolSeatWiringTest {

    /*
    {
      "責務": { "Fixture": "定員30の学校（敷地1）と定員10の学校（敷地2）を持つ都市と、在学の台帳を用意する" },
      "フィールド": {
        "parts": "都市の部品",
        "ledger": "在学の台帳（枠は0から始める）",
        "runner": "時刻を進める役（在学の台帳を接続）",
        "commands": "操作（在学の台帳を接続）"
      },
      "処理": ["敷地と学校を置く", "在学の台帳と時刻の進行を接続する", "操作を接続する"],
      "補足": ["学校は建設中なので、枠は完成まで0"]
    }
    */
    private final class Fixture {
        val parts = WorldParts.empty(SimulationClock(), GroupRegistry(), EventQueue(), TerrainGrid(30, 20, emptySet()))
        val ledger = EducationLedger(schoolSeats = 0L)
        val runner: WorldStepRunner
        val commands: CityCommands

        init {
            parts.layout.placeRoad(CellPos(0, 5), CellPos(20, 5))
            parts.layout.placePlot(PlotId(1L), PlotRect(CellPos(3, 6), 2, 2))
            parts.layout.placePlot(PlotId(2L), PlotRect(CellPos(7, 6), 2, 2))
            parts.zoning.setZone(PlotId(1L), ZoneUse.SCHOOL)
            parts.zoning.setZone(PlotId(2L), ZoneUse.SCHOOL)
            parts.lifecycle.start(BuildingId(1L), PlotId(1L), ZoneUse.SCHOOL, 0L, 10L, 30)
            parts.lifecycle.start(BuildingId(2L), PlotId(2L), ZoneUse.SCHOOL, 0L, 10L, 10)
            runner = WorldStepRunner(parts, NotificationLog(10), null, 1_000L, education = ledger)
            commands = CityCommands(parts, Treasury(0L), buildCost = 0L, education = ledger)
        }

        // 住民の番号 start から順に在学を試し、入った人数を返す（枠が埋まったら止まる）
        fun enrollUntilFull(limit: Int, start: Int = 1): Int {
            var count = 0
            for (i in start until start + limit) {
                if (!ledger.enroll(CitizenId(i.toLong()), 0L, higher = false)) break
                count++
            }
            return count
        }
    }

    /*
    {
      "責務": { "seatsFollowCompletedSchools": "学校が完成すると、在学の枠が稼働中の定員の合計（40）に増えることを確かめる" },
      "処理": ["完成の前は枠が0で、誰も入れないことを確かめる", "完成のあとは四十人まで入れることを確かめる"],
      "エラー": {},
      "補足": ["枠の値は在学の入れ具合で確かめる"]
    }
    */
    @Test
    fun seatsFollowCompletedSchools() {
        val fixture = Fixture()
        assertEquals(0, fixture.enrollUntilFull(1))
        fixture.runner.advanceTo(10L)
        assertEquals(40, fixture.enrollUntilFull(100))
    }

    /*
    {
      "責務": { "demolitionBelowEnrollmentIsRefused": "在学が残る枠を超える学校の撤去が拒否され、建物が稼働のまま残ることを確かめる" },
      "処理": ["完成させ、三十五人入れる", "定員30の学校を撤去しようとして拒否されることを確かめる"],
      "補足": ["撤去後の枠は10で、在学の35を下回る"]
    }
    */
    @Test
    fun demolitionBelowEnrollmentIsRefused() {
        val fixture = Fixture()
        fixture.runner.advanceTo(10L)
        assertEquals(35, fixture.enrollUntilFull(35))
        val result = fixture.commands.demolishBuilding(BuildingId(1L))
        assertFalse(result.ok)
        assertEquals(BuildingState.OPERATING, fixture.parts.lifecycle.buildingOf(BuildingId(1L))?.state)
        // 拒否のあとも在学は三十五人のまま、枠も変わらない
        assertEquals(35, fixture.ledger.enrolledCount())
    }

    /*
    {
      "責務": { "demolitionWithinEnrollmentIsAllowedAndSyncsSeats": "在学が撤去後の枠に収まる時は撤去でき、枠が撤去後の定員に縮むことを確かめる" },
      "処理": ["完成させ、五人入れる", "定員30の学校を撤去し、成功することを確かめる", "枠が10に縮み、残りの五人分しか入れないことを確かめる"],
      "補足": ["撤去中の学校は枠に数えない"]
    }
    */
    @Test
    fun demolitionWithinEnrollmentIsAllowedAndSyncsSeats() {
        val fixture = Fixture()
        fixture.runner.advanceTo(10L)
        assertEquals(5, fixture.enrollUntilFull(5))
        val result = fixture.commands.demolishBuilding(BuildingId(1L))
        assertTrue(result.ok)
        assertEquals(BuildingState.DEMOLISHING, fixture.parts.lifecycle.buildingOf(BuildingId(1L))?.state)
        // 枠は10に縮む。在学は五人なので、あと五人しか入らない
        assertEquals(5, fixture.enrollUntilFull(100, start = 6))
    }

    /*
    {
      "責務": { "updateSeatsRejectsBelowEnrollment": "枠を在学より少なく同期しようとすると拒否され、枠が変わらないことを確かめる" },
      "処理": ["在学三人の台帳を作る", "二に同期しようとして例外を確かめる", "三に同期できることを確かめる"],
      "エラー": { "IllegalArgumentException": "期待どおり発生する" }
    }
    */
    @Test
    fun updateSeatsRejectsBelowEnrollment() {
        val ledger = EducationLedger(schoolSeats = 5L)
        for (i in 1L..3L) assertTrue(ledger.enroll(CitizenId(i), 0L, higher = false))
        assertThrows(IllegalArgumentException::class.java) { ledger.updateSeats(2L) }
        assertThrows(IllegalArgumentException::class.java) { ledger.updateSeats(-1L) }
        ledger.updateSeats(3L)
        assertFalse(ledger.enroll(CitizenId(4L), 0L, higher = false))
    }
}
