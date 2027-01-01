package com.tomiya.citybuilder.process

/*
{
  "責務": { "CityCommands": "UIからの建設の操作を受け、検査して都市に反映し、結果（成功・理由）を返す" },
  "フィールド": {
    "parts": "都市の部品（操作で状態が変わる）",
    "education": "在学の台帳（無い場合は在学の検査をしない。学校の枠を同期する）",
    "expansionPerPeriod": "期ごとの建物の増設の上限（設定値。0 以上。既定 1）",
    "fiscalPeriodMs": "財政の期間の長さ（期の番号を決める。既定は全期間で一期間）"
  },
  "処理": [
    "道路を置く操作を、配置の検査に通す",
    "敷地を置く操作を、配置の検査に通す",
    "用途を指定する操作を、敷地の存在に確かめて反映する",
    "建物の建設を、用途・敷地・資金（本Phaseでは無し）の検査に通す",
    "建物の撤去を、在学の検査に通す（在学が残る枠を超える学校は撤去しない）",
    "例外を理由つきの結果に変える（UIへ例外を出さない）"
  ],
  "副作用": { "layout": "道路・敷地を追加する", "zoning": "用途を変える", "lifecycle": "建物の建設を始める" },
  "補足": ["検査に失敗しても何も変えない（各部品の検査がその保証を持つ）", "資金・料金は後続（GAME_BALANCE のデータ）"]
}
*/
final class CityCommands(
    private val parts: WorldParts,
    private val treasury: Treasury,
    private val buildCost: Long,
    private val education: EducationLedger? = null,
    private val expansionPerPeriod: Int = 1,
    private val fiscalPeriodMs: Long = Long.MAX_VALUE,
) {
    init {
        // 建設費は負にならない
        require(buildCost >= 0) { "建設費は 0 以上である必要があります: $buildCost" }
        // 増設の上限は負にならない
        require(expansionPerPeriod >= 0) { "増設の上限は 0 以上である必要があります: $expansionPerPeriod" }
        // 期の長さは 1 以上（0 で割らない）
        require(fiscalPeriodMs >= 1L) { "財政の期間は 1 以上である必要があります: $fiscalPeriodMs" }
    }

    // 今の期の番号（期が変わったら増設数を 0 に戻す）
    private var expansionPeriod: Long = 0L

    // 今の期に増設した棟数（拒否では増えない）
    private var expansionsThisPeriod: Int = 0

    /*
    {
      "責務": { "exportExpansion": "保存のために、今の期の番号と増設数を返す" },
      "戻り値": { "state": "期の番号と、その期の増設数の組" }
    }
    */
    fun exportExpansion(): Pair<Long, Int> = expansionPeriod to expansionsThisPeriod

    /*
    {
      "責務": { "restoreExpansion": "保存した期の番号と増設数に戻す（読込で増設の上限を回復させない）" },
      "引数": { "period": "期の番号", "count": "その期の増設数" },
      "エラー": { "IllegalArgumentException": "期の番号か増設数が負" }
    }
    */
    fun restoreExpansion(period: Long, count: Int) {
        require(period >= 0L && count >= 0) { "増設の状態が不正です: 期 $period、回数 $count" }
        expansionPeriod = period
        expansionsThisPeriod = count
    }

    /*
    {
      "責務": { "placeRoad": "直線の道路を置く操作" },
      "処理": ["配置の検査を通して道路を置く", "拒否の理由を結果にする"],
      "引数": { "from": "始点のセル", "to": "終点のセル" },
      "戻り値": { "result": "成功、または拒否の理由" }
    }
    */
    fun placeRoad(from: CellPos, to: CellPos): CommandResult = attempt {
        parts.layout.placeRoad(from, to)
    }

    /*
    {
      "責務": { "placePlot": "道路に接する敷地を置く操作" },
      "処理": ["配置の検査を通して敷地を置く"],
      "引数": { "id": "敷地ID", "rect": "敷地の矩形" },
      "戻り値": { "result": "成功、または拒否の理由" }
    }
    */
    fun placePlot(id: PlotId, rect: PlotRect): CommandResult = attempt {
        parts.layout.placePlot(id, rect)
    }

    /*
    {
      "責務": { "removeRoad": "道路を撤去する操作（接道が無くなる敷地がある撤去は理由つきで拒否）" },
      "引数": { "from": "始点", "to": "終点" },
      "戻り値": { "result": "成功、または拒否の理由" }
    }
    */
    fun removeRoad(from: CellPos, to: CellPos): CommandResult = attempt {
        parts.layout.removeRoad(from, to)
    }

    /*
    {
      "責務": { "removePlot": "建物の無い敷地を、用途の指定ごと撤去する操作" },
      "引数": { "plot": "敷地ID" },
      "戻り値": { "result": "成功、または拒否の理由" }
    }
    */
    fun removePlot(plot: PlotId): CommandResult = attempt {
        require(parts.layout.hasPlot(plot)) { "敷地がありません" }
        require(parts.lifecycle.buildingOnPlot(plot) == null) { "建物がある敷地は撤去できません（先に建物を撤去してください）" }
        parts.layout.removePlot(plot)
        parts.zoning.clearZone(plot)
    }

    /*
    {
      "責務": { "zonePlot": "敷地の用途を指定する操作" },
      "処理": ["敷地が配置済みか確かめる", "用途を指定する"],
      "引数": { "plot": "敷地ID", "use": "用途" },
      "戻り値": { "result": "成功、または拒否の理由" }
    }
    */
    fun zonePlot(plot: PlotId, use: ZoneUse): CommandResult = attempt {
        require(parts.layout.hasPlot(plot)) { "敷地がありません" }
        // 建物が建っている敷地の用途は変えられない（建物の用途と食い違うため）
        require(parts.lifecycle.buildingOnPlot(plot) == null) { "建物がある敷地の用途は変えられません" }
        parts.zoning.setZone(plot, use)
    }

    /*
    {
      "責務": { "startBuilding": "敷地に建物の建設を始める操作" },
      "処理": ["建設の検査（用途・敷地・建設時間）を通して建設を始める"],
      "引数": { "id": "建物ID", "plot": "敷地ID", "use": "用途", "durationMs": "建設時間", "capacity": "定員" },
      "戻り値": { "result": "成功、または拒否の理由" }
    }
    */
    fun startBuilding(id: BuildingId, plot: PlotId, use: ZoneUse, durationMs: Long, capacity: Int): CommandResult = attempt {
        // 資金が足りなければ、建物は作らない（資金の検査を先に行い、支出は建設が通った後）
        require(treasury.balance() >= buildCost) { "資金が足りません（残高 ${treasury.balance()}、必要 $buildCost）" }
        parts.lifecycle.start(id, plot, use, parts.clock.tick, durationMs, capacity)
        treasury.spend(buildCost)
    }

    /*
    {
      "責務": { "expandBuilding": "期ごとに上限まで、建物を増やす操作。学校は対象外" },
      "処理": [
        "今の期の番号を求め、期が変わっていれば増設数を 0 に戻す",
        "増設数が上限に達していれば拒否する",
        "用途が学校なら拒否する",
        "startBuilding の検査に通し、成功したら今期の増設数を 1 増やす"
      ],
      "引数": { "id": "建物ID", "plot": "敷地ID", "use": "用途", "durationMs": "建設時間", "capacity": "定員" },
      "戻り値": { "result": "成功、または拒否の理由" },
      "副作用": { "lifecycle": "建設を始める（startBuilding に従う）", "treasury": "建設費を支払う（startBuilding に従う）", "expansion": "今期の増設数を増やす" },
      "補足": ["期の番号は、時刻を財政の期間の長さで割った数（WorldStepRunner と同じ取り方）", "拒否では増設数を変えない"]
    }
    */
    fun expandBuilding(id: BuildingId, plot: PlotId, use: ZoneUse, durationMs: Long, capacity: Int): CommandResult {
        val period = parts.clock.tick / fiscalPeriodMs
        // 期が変わったら、今期の増設数を数え直す
        if (period != expansionPeriod) {
            expansionPeriod = period
            expansionsThisPeriod = 0
        }
        if (expansionsThisPeriod >= expansionPerPeriod) {
            return CommandResult.rejected("今期の増設は上限に達しています")
        }
        if (use == ZoneUse.SCHOOL) {
            return CommandResult.rejected("学校は増設の対象外です")
        }
        val result = startBuilding(id, plot, use, durationMs, capacity)
        // 建設が始まった時だけ増設数を増やす
        if (result.ok) {
            expansionsThisPeriod += 1
        }
        return result
    }

    /*
    {
      "責務": { "demolishBuilding": "建物の撤去を始める操作。稼働中の学校は、在学が残る枠を超える時は拒否する" },
      "処理": [
        "建物を引き、無ければ拒否する",
        "稼働中の学校なら、撤去後の枠が在学の数以上か確かめる",
        "撤去を始め、在学の台帳の枠を今の定員の合計に同期する"
      ],
      "引数": { "id": "撤去する建物ID" },
      "戻り値": { "result": "成功、または拒否の理由" },
      "副作用": { "lifecycle": "撤去を始める", "education": "枠を同期する" },
      "エラー": { "IllegalArgumentException": "建物が無い、在学が枠を超えて残る（何も変えない）" },
      "補足": ["在学の台帳が無い都市では、在学の検査をしない（教育を接続していない都市）"]
    }
    */
    fun demolishBuilding(id: BuildingId): CommandResult = attempt {
        val target = parts.lifecycle.buildingOf(id) ?: throw IllegalArgumentException("建物がありません: ${id.raw}")
        val ledger = education
        if (ledger != null && target.use == ZoneUse.SCHOOL && target.state == BuildingState.OPERATING) {
            val seatsAfter = SchoolSeats(parts.lifecycle).count() - target.capacity
            require(seatsAfter >= ledger.enrolledCount()) {
                "在学が残る枠を超えるため、学校は撤去できません（在学 ${ledger.enrolledCount()}、撤去後の枠 $seatsAfter）"
            }
        }
        // 撤去の時間は仕様に無いので、その場で完了させて敷地を空ける（撤去中のまま残った建物もここで完了する）
        if (target.state != BuildingState.DEMOLISHING) parts.lifecycle.beginDemolition(id)
        parts.lifecycle.finishDemolition(id)
        ledger?.updateSeats(SchoolSeats(parts.lifecycle).count())
    }

    /*
    {
      "責務": { "attempt": "操作を実行し、例外を理由つきの結果に変える" },
      "処理": ["操作を実行する", "失敗（例外）なら理由を結果にする"],
      "引数": { "operation": "実行する操作" },
      "戻り値": { "result": "成功、または拒否の理由" }
    }
    */
    private fun attempt(operation: () -> Unit): CommandResult = try {
        operation()
        CommandResult.success()
    } catch (rejected: IllegalArgumentException) {
        CommandResult.rejected(rejected.message ?: "操作できません")
    }
}
