package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.DemandReport
import com.tomiya.citybuilder.process.PopulationGrowth
import com.tomiya.citybuilder.process.CommandResult
import com.tomiya.citybuilder.process.CityWorld
import com.tomiya.citybuilder.process.GoodCategory
import com.tomiya.citybuilder.process.SimulationSettings
import com.tomiya.citybuilder.process.ZoneUse

/*
{
  "責務": { "OperationRunner": "解析された操作を、都市の操作（Process）へつなぎ、結果を利用者の文字にする" },
  "フィールド": { "world": "操作の対象の都市" },
  "処理": [
    "道路・区画・用途・建設・増設・撤去は CityCommands の操作を呼び、成否の理由を文字にする",
    "時刻は WorldStepRunner で進め、経済と状態は問い合わせだけで文字にする"
  ],
  "副作用": { "world": "道路・区画・用途・建設・撤去・時刻の操作は都市の状態を変えることがある（拒否なら変えない）" },
  "補足": [
    "ルールは持たない（検査は Process の操作が行う）",
    "表示の文言は GUI と CLI で同じものを使う"
  ]
}
*/
final class OperationRunner(
    private val world: CityWorld,
    // 一歩の長さ（ミリ秒）。設定の simulation.step_ms を入れる
    private val stepMillis: Long = SimulationSettings.DEFAULT_STEP_MILLIS,
    private val graphics: GraphicsSettings = GraphicsSettings(),
    private val simulation: SimulationSettings = SimulationSettings(),
    // 視点の命令を渡す先（省略時は溜めない。描画の側が取り出して 3D のカメラへ反映する）
    private val viewQueue: ViewCommandQueue? = null,
    // 保存・読込のコールバック（UPD を守るため UI は Data を直接 import しない）
    private val onSave: ((String) -> CommandResult)? = null,
    private val onLoad: ((String) -> CommandResult)? = null,
) {
    /*
    {
      "責務": { "run": "一つの操作を実行し、結果の文字を返す" },
      "引数": { "operation": "解析された操作" },
      "戻り値": { "message": "結果の文字（成功か、拒否の理由）" },
      "副作用": { "world": "操作に応じて都市の状態を変える", "viewQueue": "視点の操作なら、命令を溜める（渡された時だけ）" }
    }
    */
    fun run(operation: Operation): String = when (operation) {
        is RoadOperation -> report("道路を引きました", world.commands.placeRoad(operation.from, operation.to))
        is PlotOperation -> report("区画を置きました（${operation.id.raw}）", world.commands.placePlot(operation.id, operation.rect))
        is RemoveRoadOperation -> report("道路を撤去しました", world.commands.removeRoad(operation.from, operation.to))
        is RemovePlotOperation -> removePlot(operation)
        is ZoneOperation -> report("用途を決めました（区画 ${operation.plot.raw}）", world.commands.zonePlot(operation.plot, operation.use))
        is BuildOperation -> report(
            "建設を始めました（建物 ${operation.id.raw}）",
            world.commands.startBuilding(operation.id, operation.plot, operation.use, operation.durationMs, operation.capacity),
        )
        is ExpandOperation -> report(
            "増設を始めました（建物 ${operation.id.raw}）",
            world.commands.expandBuilding(operation.id, operation.plot, operation.use, operation.durationMs, operation.capacity),
        )
        is EvictOperation -> evict(operation)
        is DemolishOperation -> demolish(operation)
        is AdvanceOperation -> advance(operation.targetMs)
        is AdvanceStepsOperation -> advanceSteps(operation.steps)
        EconomyOperation -> economy()
        StatusOperation -> status()
        HelpOperation -> HELP
        SettingsViewOperation -> SettingsOperation.show(graphics, simulation).joinToString("\n")
        is ViewOperation -> {
            viewQueue?.offer(operation.command)
            viewMessage(operation.command)
        }
        is SaveOperation -> runSaveLoad("保存しました（${operation.name}）", "保存機能は未接続です", operation.name, onSave)
        is LoadOperation -> runSaveLoad("読み込みました（${operation.name}）", "読込機能は未接続です", operation.name, onLoad)
        is UtilitySupplyOperation -> {
            world.utilities.network(operation.kind).setSupply(operation.building, operation.amount)
            "インフラ供給を設定しました（建物 ${operation.building.raw}: ${operation.amount}）"
        }
        is UtilityDemandOperation -> {
            world.utilities.network(operation.kind).setDemand(operation.building, operation.amount)
            "インフラ需要を設定しました（建物 ${operation.building.raw}: ${operation.amount}）"
        }
        is UtilityConnectOperation -> runCatching {
            world.utilities.network(operation.kind).connect(operation.a, operation.b)
            "インフラを接続しました（${operation.a.raw} - ${operation.b.raw}）"
        }.getOrElse { "できません: ${it.message}" }
        is ServiceCapacityOperation -> {
            world.services.setFacilityCapacity(operation.kind, operation.building, operation.capacity)
            "公共サービス能力を設定しました（建物 ${operation.building.raw}: ${operation.capacity}）"
        }
        is ServiceDemandOperation -> {
            world.services.setDemand(operation.kind, operation.amount)
            "公共サービス需要を設定しました（${operation.amount}）"
        }
        ClimateStatusOperation -> {
            val c = world.climate.snapshot()
            val active = world.disasters.activeIncidents().size
            val visitors = world.externalPort.totalVisitors()
            "環境: ${c.season}/${c.weather} 電力補正 ${c.powerDemandPercent}% 移動補正 ${c.travelTimePercent}% / 災害 ${active} 件 / 来訪 ${visitors} 人"
        }
        is SetClimateOperation -> {
            world.climate.update(operation.season, operation.weather)
            val c = world.climate.snapshot()
            "天候を更新しました（${c.season}/${c.weather}）"
        }
        is DisasterTriggerOperation -> runCatching {
            world.disasters.trigger(operation.id, operation.kind, operation.severity, emptySet())
            "災害を記録しました（ID ${operation.id.raw}）"
        }.getOrElse { "できません: ${it.message}" }
        is DisasterResolveOperation -> {
            if (world.disasters.resolve(operation.id)) {
                "災害を復旧しました（ID ${operation.id.raw}）"
            } else {
                "できません: 進行中の災害がありません（ID ${operation.id.raw}）"
            }
        }
        is ResourceSetOperation -> {
            world.resources.setReserve(operation.plot, operation.kind, operation.amount)
            "資源残量を設定しました（区画 ${operation.plot.raw}: ${operation.amount}）"
        }
        is ResourceExtractOperation -> {
            val taken = world.resources.extract(operation.plot, operation.kind, operation.amount)
            "資源を採取しました（区画 ${operation.plot.raw}: ${taken}）"
        }
        is TradeOperation -> {
            if (operation.isExport) {
                world.externalPort.recordExport(operation.good, operation.amount)
                "輸出を記録しました（${GOOD_LABELS.getValue(operation.good)} ${operation.amount}）"
            } else {
                world.externalPort.recordImport(operation.good, operation.amount)
                "輸入を記録しました（${GOOD_LABELS.getValue(operation.good)} ${operation.amount}）"
            }
        }
        is VisitorsOperation -> {
            world.externalPort.recordVisitors(operation.count)
            "来訪を記録しました（+${operation.count} 人）"
        }
        is DistrictPolicyOperation -> {
            world.districts.setPolicy(operation.id, operation.policy)
            "地区政策を更新しました（地区 ${operation.id.raw}）"
        }
        is DistrictAssignOperation -> runCatching {
            world.districts.assignBuilding(operation.building, operation.district)
            "建物を地区へ割り当てました（建物 ${operation.building.raw} → 地区 ${operation.district.raw}）"
        }.getOrElse { "できません: ${it.message}" }
        is TransitLineAddOperation -> runCatching {
            world.transit.registerLine(operation.line)
            "路線を登録しました（路線 ${operation.line.id.raw}）"
        }.getOrElse { "できません: ${it.message}" }
    }

    /*
    {
      "責務": { "runSaveLoad": "保存・読込のコールバックを呼び、結果を文字にする" },
      "引数": {
        "success": "成功時の文言",
        "disconnected": "コールバック未接続時の文言",
        "name": "保存先の名前",
        "action": "実行するコールバック（無ければ null）"
      },
      "戻り値": { "String": "結果の文言" }
    }
    */
    private fun runSaveLoad(
        success: String,
        disconnected: String,
        name: String,
        action: ((String) -> CommandResult)?,
    ): String {
        val handler = action ?: return disconnected
        return report(success, handler(name))
    }

    /*
    {
      "責務": { "viewMessage": "視点の命令を、利用者に見せる文字にする" },
      "引数": { "command": "視点の命令" },
      "戻り値": { "message": "命令の内容の文字" },
      "副作用": { "なし": "カメラへは触れず、盤面も変えない（反映は画面の側が viewQueue から取り出して行う）" }
    }
    */
    private fun viewMessage(command: ViewCommand): String = when (command) {
        is ViewRotate -> "視点を ${command.degrees} 度回す命令を出しました"
        is ViewTilt -> "視点を ${command.degrees} 度傾ける命令を出しました"
        is ViewZoom -> "視点を ${command.factor} 倍にする命令を出しました"
        ViewReset -> "視点を既定に戻す命令を出しました"
    }

    /*
    {
      "責務": { "evict": "住宅の住民を全員退去させ、人数を返す" },
      "戻り値": { "message": "退去した人数の文字、または拒否の理由" }
    }
    */
    private fun evict(operation: EvictOperation): String = try {
        val growth = PopulationGrowth(world.parts.lifecycle, world.employment, world.parts.households)
        val count = growth.dismissAll(operation.id)
        "${count}人が退去しました（建物 ${operation.id.raw}）"
    } catch (rejected: IllegalArgumentException) {
        "できません: ${rejected.message}"
    }

    /*
    {
      "責務": { "demolish": "建物を撤去し、その建物の供給と施設の登録も外す" },
      "戻り値": { "message": "結果の文字" }
    }
    */
    private fun demolish(operation: DemolishOperation): String {
        val result = world.commands.demolishBuilding(operation.id)
        if (result.ok) {
            world.utilities.removeBuilding(operation.id)
            world.services.removeFacility(operation.id)
        }
        return report("撤去しました（建物 ${operation.id.raw}）", result)
    }

    /*
    {
      "責務": { "removePlot": "区画を撤去し、その資源残量も消す" },
      "戻り値": { "message": "結果の文字" }
    }
    */
    private fun removePlot(operation: RemovePlotOperation): String {
        val result = world.commands.removePlot(operation.id)
        if (result.ok) world.resources.forget(operation.id)
        return report("区画を撤去しました（${operation.id.raw}）", result)
    }

    /*
    {
      "責務": { "report": "CommandResult を、成功か拒否の文字にする" },
      "引数": { "success": "成功した時の文字", "result": "Process の結果" },
      "戻り値": { "message": "利用者に見せる文字" }
    }
    */
    private fun report(success: String, result: CommandResult): String =
        if (result.ok) success else "できません: ${result.reason}"

    /*
    {
      "責務": { "advanceSteps": "歩数を時刻に直して進める（一歩は stepMillis）" },
      "引数": { "steps": "進める歩数" },
      "戻り値": { "message": "時刻と進めた回数の文字、または拒否の理由" },
      "補足": ["歩数の上限は一度に進められる時間（MAX_ADVANCE_MS）から決める"]
    }
    */
    fun advanceSteps(steps: Long): String {
        val maxSteps = MAX_ADVANCE_MS / stepMillis
        if (steps > maxSteps) return "一度に進められるのは $maxSteps 歩までです（指定は $steps 歩）"
        return advance(world.parts.clock.tick + steps * stepMillis)
    }

    /*
    {
      "責務": { "advance": "論理時刻を指定の時刻まで進め、進めた回数を文字にする" },
      "引数": { "targetMs": "進める先の時刻（ミリ秒）" },
      "戻り値": { "message": "時刻と進めた回数の文字" },
      "副作用": { "world": "時刻と経済・財政の処理を進める" }
    }
    */
    private fun advance(targetMs: Long): String {
        if (targetMs < world.parts.clock.tick) return "時刻は現在（${world.parts.clock.tick} ms）より前に戻せません"
        if (targetMs - world.parts.clock.tick > MAX_ADVANCE_MS) {
            return "一度に進められるのは ${MAX_ADVANCE_MS} ms までです（指定は ${targetMs - world.parts.clock.tick} ms 先）"
        }
        val steps = world.runner.advanceTo(targetMs)
        return "時刻を $targetMs ms まで進めました（処理 $steps 回）"
    }

    /*
    {
      "責務": { "economy": "商品ごとの在庫と輸送中の数を文字にする" },
      "戻り値": { "message": "商品ごとの一行ずつの表" },
      "副作用": { "なし": "問い合わせだけを行う" }
    }
    */
    private fun economy(): String = GoodCategory.entries.joinToString("\n") { good ->
        "${GOOD_LABELS.getValue(good)}: 在庫 ${world.inventory.totalStock(good)} / 輸送中 ${world.inventory.inTransit(good)}"
    }

    /*
    {
      "責務": { "status": "時刻、用途ごとの操業中の建物、財布の残高を文字にする" },
      "戻り値": { "message": "状態の複数行の文字" },
      "副作用": { "なし": "問い合わせだけを行う" }
    }
    */
    private fun status(): String {
        // 40 桁で折り返されないように、用途の数は二行に分ける
        val half = ZoneUse.entries.size / 2 + 1
        return listOf(
            // 文字の画面は結果を5行までしか出さないため、時刻と残高は一行にする
            "時刻: ${world.parts.clock.tick} ms / 残高: ${world.parts.treasury.balance()}",
            "操業中の建物:",
            "  " + ZoneUse.entries.take(half).joinToString(" / ") { "${USE_LABELS.getValue(it)} ${world.parts.lifecycle.countOperating(it)}" },
            "  " + ZoneUse.entries.drop(half).joinToString(" / ") { "${USE_LABELS.getValue(it)} ${world.parts.lifecycle.countOperating(it)}" },
            vacancyLine(),
        ).joinToString("\n")
    }

    /*
    {
      "責務": { "vacancyLine": "住民が来る条件（住宅と雇用の空き）を一行にする" },
      "戻り値": { "line": "空きの数。どちらかが無ければ、住民が来ないことを添える" }
    }
    */
    private fun vacancyLine(): String {
        val housing = DemandReport(world.parts.lifecycle, 0).housingVacancy()
        val jobs = world.employment.vacantJobs()
        val note = if (housing == 0 || jobs == 0) "（住民は来ない）" else ""
        return "空き: 住宅 $housing / 雇用 $jobs$note"
    }

    private companion object {
        // 一回の「時刻」で進められる最大の長さ（ミリ秒）。大きすぎると入力が長く止まるため上限を置く
        const val MAX_ADVANCE_MS = 86_400_000L

        // 操作の書き方（ヘルプ）
        const val HELP = "道路 <x1> <y1> <x2> <y2> / 区画 <番号> <x1> <y1> <x2> <y2> / 用途 <区画> <住宅|商業|工業|オフィス|学校> / " +
            "建設 <建物> <区画> <用途> <期間ms> <容量> / 増設 <建物> <区画> <用途> <期間ms> [容量] / 退去 <建物> / 撤去 <建物> / 道路撤去 <x1> <y1> <x2> <y2> / 区画撤去 <区画> / 経済 / 時刻 <ミリ秒> または 時刻 <歩数>歩 / 状態 / " +
            "視点 回転 <度> / 視点 傾き <度> / 視点 ズーム <倍率> / 視点 戻す / 保存 <名前> / 読込 <名前> / " +
            "インフラ / 公共 / 環境 / 天候 / 災害 / 資源 / 貿易 / 地区 / 交通"

        // 商品と用途の表示名
        val GOOD_LABELS = mapOf(
            GoodCategory.FOOD to "食料",
            GoodCategory.DAILY_GOODS to "日用品",
            GoodCategory.BUILDING_MATERIAL to "建材",
            GoodCategory.FUEL to "燃料",
            GoodCategory.INDUSTRIAL_MATERIAL to "工業材料",
        )
        val USE_LABELS = mapOf(
            ZoneUse.RESIDENTIAL to "住宅",
            ZoneUse.COMMERCIAL to "商業",
            ZoneUse.INDUSTRIAL to "工業",
            ZoneUse.OFFICE to "オフィス",
            ZoneUse.SCHOOL to "学校",
        )
    }
}
