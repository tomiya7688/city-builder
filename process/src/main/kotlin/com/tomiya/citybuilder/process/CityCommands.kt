package com.tomiya.citybuilder.process

/*
{
  "責務": { "CityCommands": "UIからの建設の操作を受け、検査して都市に反映し、結果（成功・理由）を返す" },
  "フィールド": {
    "parts": "都市の部品（操作で状態が変わる）"
  },
  "処理": [
    "道路を置く操作を、配置の検査に通す",
    "敷地を置く操作を、配置の検査に通す",
    "用途を指定する操作を、敷地の存在に確かめて反映する",
    "建物の建設を、用途・敷地・資金（本Phaseでは無し）の検査に通す",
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
) {
    init {
        // 建設費は負にならない
        require(buildCost >= 0) { "建設費は 0 以上である必要があります: $buildCost" }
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
