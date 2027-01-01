package com.tomiya.citybuilder.desktop

import com.tomiya.citybuilder.data.SaveFileStore
import com.tomiya.citybuilder.process.CityBalance
import com.tomiya.citybuilder.process.CityWorld
import com.tomiya.citybuilder.process.CommandResult
import com.tomiya.citybuilder.process.DemandReport
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.process.SimulationSettings
import com.tomiya.citybuilder.process.TrafficGraph
import com.tomiya.citybuilder.process.WorldSnapshotter
import com.tomiya.citybuilder.ui.CityCommandText
import com.tomiya.citybuilder.ui.CityStatisticsView
import com.tomiya.citybuilder.ui.GraphicsSettings
import com.tomiya.citybuilder.ui.OperationRunner
import com.tomiya.citybuilder.ui.ViewCommandQueue

/*
{
  "責務": { "CitySession": "遊んでいる都市と、その都市に結び付く操作の入り口・統計を一組で持ち、読込で丸ごと入れ替える" },
  "フィールド": {
    "world": "現在の都市（画面はここから読む。読込に成功すると入れ替わる）"
  },
  "処理": [
    "起動時に空の都市を作る",
    "保存は現在の都市を保存先へ書く",
    "読込は保存から都市を復元し、成功した時だけ入れ替える（失敗した時は今の都市を保つ）"
  ],
  "副作用": { "ファイル": "保存で書き、読込で読む" }
}
*/
final class CitySession(
    private val balance: CityBalance,
    clock: SimulationClock,
    private val simulation: SimulationSettings,
    private val graphics: GraphicsSettings,
    private val viewQueue: ViewCommandQueue,
    private val store: SaveFileStore,
) {
    private val snapshotter = WorldSnapshotter()

    // 現在の都市に結び付く部品の組。都市を入れ替える時は組ごと作り直す
    private var bound: Bound = bind(balance.newWorld(clock))

    val world: CityWorld
        get() = bound.world

    /*
    {
      "責務": { "run": "一行の操作を、現在の都市に実行する" },
      "引数": { "line": "操作の文" },
      "戻り値": { "message": "結果の文字" },
      "副作用": { "world": "操作に応じて変わる。読込の操作なら入れ替わる" }
    }
    */
    fun run(line: String): String = bound.text.run(line)

    /*
    {
      "責務": { "advanceSteps": "現在の都市の時刻を歩数だけ進める" },
      "引数": { "steps": "進める歩数" },
      "副作用": { "world": "時刻が進む" }
    }
    */
    fun advanceSteps(steps: Long) {
        bound.runner.advanceSteps(steps)
    }

    /*
    {
      "責務": { "statistics": "現在の都市の統計パネルの文字を作る" },
      "戻り値": { "text": "統計の文字" }
    }
    */
    fun statistics(): String = bound.view.render()

    // 現在の都市を保存先へ書く
    private fun save(slot: String): CommandResult = try {
        val current = world
        val snapshot = snapshotter.capture(
            parts = current.parts,
            employment = current.employment,
            inventory = current.inventory,
            education = current.education,
            utilities = current.utilities,
            services = current.services,
            climate = current.climate,
            resources = current.resources,
            externalPort = current.externalPort,
            districts = current.districts,
            disasters = current.disasters,
            transit = current.transit,
            commands = current.commands,
        )
        store.save(slot, snapshot, "default")
        CommandResult.success()
    } catch (error: Exception) {
        CommandResult.rejected(error.message ?: "保存に失敗しました")
    }

    // 保存から都市を復元して入れ替える。復元の途中で失敗した時は何も変えない
    private fun load(slot: String): CommandResult = try {
        val graph = TrafficGraph.create(emptyList(), emptyList(), emptySet())
        bound = bind(balance.restoreWorld(store.load(slot), graph))
        CommandResult.success()
    } catch (error: Exception) {
        CommandResult.rejected(error.message ?: "読込に失敗しました")
    }

    // 都市に、操作の入り口と統計を結び付ける
    private fun bind(city: CityWorld): Bound {
        val runner = OperationRunner(
            city,
            simulation.stepMillis,
            graphics,
            simulation,
            viewQueue = viewQueue,
            onSave = { slot -> save(slot) },
            onLoad = { slot -> load(slot) },
        )
        // 就業数と雇用の空きは、都市の勤務先の登録（CityWorld.employment）から読む
        val view = CityStatisticsView(
            city.parts.lifecycle,
            city.parts.households,
            DemandReport(city.parts.lifecycle, balance.jobsPerBuilding),
            city.parts.treasury,
            employment = city.employment,
            utilities = city.utilities,
            services = city.services,
        )
        return Bound(city, runner, CityCommandText(runner, balance.housingCapacity), view)
    }

    // 一つの都市に結び付く部品の組
    private final class Bound(
        val world: CityWorld,
        val runner: OperationRunner,
        val text: CityCommandText,
        val view: CityStatisticsView,
    )
}
