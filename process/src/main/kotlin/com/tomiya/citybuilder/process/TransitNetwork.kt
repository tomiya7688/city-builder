package com.tomiya.citybuilder.process

/*
{
  "責務": { "TransitStopId": "公共交通の停留所・駅を識別する値" },
  "フィールド": { "raw": "停留所番号（1以上）" },
  "エラー": { "IllegalArgumentException": "raw が 1 未満" }
}
*/
@JvmInline
value class TransitStopId(val raw: Long) {
    init {
        require(raw >= 1L) { "TransitStopId は 1 以上である必要があります: $raw" }
    }
}

/*
{
  "責務": { "TransitLineId": "公共交通の路線を識別する値" },
  "フィールド": { "raw": "路線番号（1以上）" },
  "エラー": { "IllegalArgumentException": "raw が 1 未満" }
}
*/
@JvmInline
value class TransitLineId(val raw: Long) {
    init {
        require(raw >= 1L) { "TransitLineId は 1 以上である必要があります: $raw" }
    }
}

/*
{
  "責務": { "TransitMode": "公共交通の種別を区別する" },
  "補足": ["バス(#28)・鉄道/地下鉄(#30)に対応"]
}
*/
enum class TransitMode {
    BUS,
    RAIL,
}

/*
{
  "責務": { "TransitLine": "1 本の公共交通路線（停留所列と 1 便あたりの定員）を表す" },
  "フィールド": {
    "id": "路線ID",
    "mode": "種別（BUS / RAIL）",
    "stops": "経由する停留所ID列（2 箇所以上・重複なし）",
    "vehicleCapacity": "1 車両あたりの乗車定員（1 以上）"
  }
}
*/
final data class TransitLine(
    val id: TransitLineId,
    val mode: TransitMode,
    val stops: List<TransitStopId>,
    val vehicleCapacity: Int,
) {
    init {
        require(stops.size >= 2) { "路線には 2 つ以上の停留所が必要です: ${id.raw}" }
        require(stops.toSet().size == stops.size) { "路線内に重複する停留所があります: ${id.raw}" }
        require(vehicleCapacity >= 1) { "車両定員は 1 以上である必要があります: $vehicleCapacity" }
    }
}

/*
{
  "責務": { "TransitNetwork": "公共交通の路線・停留所・乗降・乗換可能判定を管理する（Phase 2 基盤）" },
  "フィールド": {
    "lines": "登録済みの路線（非公開）",
    "passengersByLine": "路線ごとの乗車中乗客ID集合（非公開）"
  },
  "処理": [
    "路線の登録・削除を行う",
    "定員内で乗車・降車を行う",
    "乗換可能な共通停留所を判定する"
  ],
  "エラー": { "IllegalArgumentException": "路線ID重複・未登録路線・定員超過・不正な乗降" }
}
*/
final class TransitNetwork {
    private val lines = LinkedHashMap<TransitLineId, TransitLine>()
    private val passengersByLine = HashMap<TransitLineId, MutableSet<CitizenId>>()

    /*
    {
      "責務": { "registerLine": "新しい路線を登録する" },
      "引数": { "line": "登録する路線" },
      "エラー": { "IllegalArgumentException": "同じ路線IDが既に登録済み" }
    }
    */
    fun registerLine(line: TransitLine) {
        require(line.id !in lines) { "路線が既に登録されています: ${line.id.raw}" }
        lines[line.id] = line
        passengersByLine[line.id] = LinkedHashSet()
    }

    /*
    {
      "責務": { "removeLine": "路線と乗車記録を削除する" },
      "引数": { "id": "削除する路線ID" }
    }
    */
    fun removeLine(id: TransitLineId) {
        lines.remove(id)
        passengersByLine.remove(id)
    }

    /*
    {
      "責務": { "board": "乗客を路線に乗車させる（定員未満の時だけ許可）" },
      "引数": { "lineId": "路線ID", "citizen": "乗車する住民ID" },
      "戻り値": { "Boolean": "乗車できたら true、満員なら false" },
      "エラー": { "IllegalArgumentException": "未登録の路線ID" }
    }
    */
    fun board(lineId: TransitLineId, citizen: CitizenId): Boolean {
        val line = requireLine(lineId)
        val riders = passengersByLine.getValue(lineId)
        if (citizen in riders) return false
        if (riders.size >= line.vehicleCapacity) return false
        return riders.add(citizen)
    }

    /*
    {
      "責務": { "alight": "乗客を路線から降車させる" },
      "引数": { "lineId": "路線ID", "citizen": "降車する住民ID" },
      "戻り値": { "Boolean": "乗車中で降車できたら true" },
      "エラー": { "IllegalArgumentException": "未登録の路線ID" }
    }
    */
    fun alight(lineId: TransitLineId, citizen: CitizenId): Boolean {
        requireLine(lineId)
        return passengersByLine.getValue(lineId).remove(citizen)
    }

    /*
    {
      "責務": { "passengerCount": "指定路線の現在の乗車人数を返す" },
      "引数": { "lineId": "路線ID" },
      "戻り値": { "Int": "乗車人数" }
    }
    */
    fun passengerCount(lineId: TransitLineId): Int {
        requireLine(lineId)
        return passengersByLine.getValue(lineId).size
    }

    /*
    {
      "責務": { "transferStops": "2 つの路線で乗換できる共通停留所一覧を返す" },
      "引数": { "from": "乗換元の路線ID", "to": "乗換先の路線ID" },
      "戻り値": { "List<TransitStopId>": "共通停留所（番号昇順）" }
    }
    */
    fun transferStops(from: TransitLineId, to: TransitLineId): List<TransitStopId> {
        val a = requireLine(from).stops.toSet()
        val b = requireLine(to).stops.toSet()
        return a.intersect(b).sortedBy { it.raw }
    }

    /*
    {
      "責務": { "linesServing": "指定停留所を通る路線ID一覧を返す" },
      "引数": { "stop": "停留所ID" },
      "戻り値": { "List<TransitLineId>": "該当する路線ID一覧（番号昇順）" }
    }
    */
    fun linesServing(stop: TransitStopId): List<TransitLineId> =
        lines.values.filter { stop in it.stops }.map { it.id }.sortedBy { it.raw }

    /*
    {
      "責務": { "exportLines": "登録済みの全路線を番号昇順で返す（保存用）" }
    }
    */
    fun exportLines(): List<TransitLine> =
        lines.values.sortedBy { it.id.raw }

    /*
    {
      "責務": { "requireLine": "登録済み路線を返す。未登録なら例外を投げる" },
      "引数": { "id": "路線ID" },
      "戻り値": { "TransitLine": "登録済み路線" }
    }
    */
    private fun requireLine(id: TransitLineId): TransitLine =
        lines[id] ?: throw IllegalArgumentException("未登録の路線です: ${id.raw}")
}
