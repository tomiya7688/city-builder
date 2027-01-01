package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.BuildingId
import com.tomiya.citybuilder.process.CellPos
import com.tomiya.citybuilder.process.CityBalanceReader
import com.tomiya.citybuilder.process.PlotId
import com.tomiya.citybuilder.process.PlotRect
import com.tomiya.citybuilder.process.ZoneUse

/*
{
  "責務": { "ParseResult": "一行の解析の結果（操作か、理由つきの拒否）" },
  "補足": ["操作（ParsedOperation）と拒否の理由（ParseRejected）の二つだけを持つ"]
}
*/
sealed interface ParseResult

/*
{
  "責務": { "ParsedOperation": "解析に成功した操作を持つ" },
  "フィールド": { "operation": "解析した操作" }
}
*/
final data class ParsedOperation(val operation: Operation) : ParseResult

/*
{
  "責務": { "ParseRejected": "解析できなかった理由を持つ" },
  "フィールド": { "reason": "利用者に見せる理由の文字" }
}
*/
final data class ParseRejected(val reason: String) : ParseResult

/*
{
  "責務": { "OperationParser": "一行の文字（CLI の文法）を、都市の操作（Operation）へ直す。実行はしない" },
  "処理": [
    "全角と半角の空白で区切る",
    "先頭の語で操作を決め、引数を数と用途の語として読む",
    "形や範囲が違えば、どこが違うかを一行の理由で返す"
  ],
  "補足": [
    "Process の状態へは触れない（純粋な解析）",
    "数は十進の整数だけ受け付ける。範囲の最終的な検査は Process の操作が行う",
    "建物番号と区画番号は1以上、時刻は0以上、容量は1以上の整数だけ受け付ける",
    "住宅の建設は容量を省略できる。省略した時は、設定値の住宅の定員（既定は 4）を使う"
  ]
}
*/
object OperationParser {
    /*
    {
      "責務": { "parse": "一行を解析して、操作か理由のどちらかを返す" },
      "引数": {
        "line": "利用者が入力した一行",
        "defaultHousingCapacity": "住宅の建設で容量を省略した時に使う定員（1 以上。既定は設定値の既定 4）"
      },
      "戻り値": { "Operation or String": "操作、または使い方を含む理由の文字" },
      "副作用": { "なし": "状態を変えない" }
    }
    */
    fun parse(
        line: String,
        defaultHousingCapacity: Int = CityBalanceReader.DEFAULT_HOUSING_CAPACITY,
    ): ParseResult {
        require(defaultHousingCapacity >= 1) { "住宅の既定の定員は 1 以上である必要があります: $defaultHousingCapacity" }
        val words = line.trim().split(SEPARATOR).filter { it.isNotEmpty() }
        if (words.isEmpty()) return ParseRejected(HELP_HINT)
        val args = words.drop(1)
        return when (words[0]) {
            "道路" -> road(args)
            "区画" -> plot(args)
            "用途" -> zone(args)
            "建設" -> build(args, defaultHousingCapacity)
            "増設" -> expand(args, defaultHousingCapacity)
            "撤去" -> demolish(args)
            "退去" -> evict(args)
            "道路撤去" -> removeRoad(args)
            "区画撤去" -> removePlot(args)
            "経済" -> exact(args, EconomyOperation, "経済")
            "時刻" -> advance(args)
            "状態" -> exact(args, StatusOperation, "状態")
            "ヘルプ" -> exact(args, HelpOperation, "ヘルプ")
            "保存" -> saveLoad(args, "保存 <名前>") { SaveOperation(it) }
            "読込" -> saveLoad(args, "読込 <名前>") { LoadOperation(it) }
            "インフラ" -> utility(args)
            "公共" -> service(args)
            "環境" -> exact(args, ClimateStatusOperation, "環境")
            "天候" -> climate(args)
            "災害" -> disaster(args)
            "資源" -> resource(args)
            "貿易" -> trade(args)
            "地区" -> district(args)
            "交通" -> transit(args)
            "視点" -> view(line)
            "設定" -> if (args.isEmpty()) exact(args, SettingsViewOperation, "設定") else ParseRejected("設定の変更は次の起動から、設定ファイルで行います")
            else -> ParseRejected("不明な操作です: ${words[0]}。$HELP_HINT")
        }
    }

    /*
    {
      "責務": { "road": "道路の引数（始点と終点の x y）を読む" },
      "引数": { "args": "操作名の後の語" },
      "戻り値": { "ParseResult": "道路の操作、または理由" }
    }
    */
    private fun road(args: List<String>): ParseResult {
        if (args.size != 4) return badUsage("道路 <x1> <y1> <x2> <y2>", args)
        val n = ints(args) ?: return badUsage("道路 <x1> <y1> <x2> <y2>", args)
        return ParsedOperation(RoadOperation(CellPos(n[0], n[1]), CellPos(n[2], n[3])))
    }

    /*
    {
      "責務": { "plot": "区画の引数（番号と範囲）を読む" },
      "引数": { "args": "操作名の後の語" },
      "戻り値": { "ParseResult": "区画の操作、または理由" },
      "補足": ["番号は1以上", "幅と高さは1以上（PlotRect の検査と同じ）"]
    }
    */
    private fun plot(args: List<String>): ParseResult {
        val usage = "区画 <番号> <x1> <y1> <x2> <y2>"
        if (args.size != 5) return badUsage(usage, args)
        val n = ints(args) ?: return badUsage(usage, args)
        val id = n[0].takeIf { it >= 1 } ?: return ParseRejected("区画の番号は 1 以上です: ${n[0]}")
        if (n[1] < 0 || n[2] < 0 || n[3] < 0 || n[4] < 0) return ParseRejected("座標は 0 以上で指定してください")
        // 幅と高さは Long で数えて溢れを防ぐ（両端を含む）
        val width = n[3].toLong() - n[1] + 1
        val height = n[4].toLong() - n[2] + 1
        if (width < 1 || height < 1) return ParseRejected("区画の範囲は左上から右下の順で指定してください")
        if (width > MAX_PLOT_SIDE || height > MAX_PLOT_SIDE) {
            return ParseRejected("区画の一辺は $MAX_PLOT_SIDE セル以下にしてください（${width}x$height）")
        }
        return ParsedOperation(
            PlotOperation(PlotId(id.toLong()), PlotRect(CellPos(n[1], n[2]), width.toInt(), height.toInt())),
        )
    }

    /*
    {
      "責務": { "zone": "用途の引数（区画と用途の語）を読む" },
      "引数": { "args": "操作名の後の語" },
      "戻り値": { "ParseResult": "用途の操作、または理由" }
    }
    */
    private fun zone(args: List<String>): ParseResult {
        val usage = "用途 <区画番号> <住宅|商業|工業|オフィス|学校>"
        if (args.size != 2) return badUsage(usage, args)
        val id = positive(args[0]) ?: return ParseRejected("区画の番号は 1 以上の整数です: ${args[0]}")
        val use = USES[args[1]] ?: return ParseRejected("用途は 住宅・商業・工業・オフィス・学校 のいずれかです: ${args[1]}")
        return ParsedOperation(ZoneOperation(PlotId(id.toLong()), use))
    }

    /*
    {
      "責務": { "build": "建設の引数（番号、区画、用途、期間、容量）を読む。住宅は容量を省略できる" },
      "引数": {
        "args": "操作名の後の語",
        "defaultHousingCapacity": "住宅で容量を省略した時に使う定員（1 以上）"
      },
      "戻り値": { "ParseResult": "建設の操作、または理由" },
      "補足": ["容量を省略できるのは住宅だけ。商業など他の用途は、省略すると使い方を返す", "容量があれば、省略時の既定より容量の引数を優先する"]
    }
    */
    private fun build(args: List<String>, defaultHousingCapacity: Int): ParseResult =
        placement(args, defaultHousingCapacity, "建設") { id, plot, use, duration, capacity ->
            BuildOperation(id, plot, use, duration, capacity)
        }

    /*
    {
      "責務": { "expand": "増設の引数を建設と同じ形で読む。住宅は容量を省略できる" },
      "引数": {
        "args": "操作名の後の語",
        "defaultHousingCapacity": "住宅で容量を省略した時に使う定員（1 以上）"
      },
      "戻り値": { "ParseResult": "増設の操作、または理由" },
      "補足": ["判定（上限・学校の除外）は CityCommands 側で行うため、ここでは形と数だけを見る"]
    }
    */
    private fun expand(args: List<String>, defaultHousingCapacity: Int): ParseResult =
        placement(args, defaultHousingCapacity, "増設") { id, plot, use, duration, capacity ->
            ExpandOperation(id, plot, use, duration, capacity)
        }

    /*
    {
      "責務": { "placement": "建設と増設が共有する引数（建物番号、区画、用途、期間、容量）を読み、作る操作を make に任せる" },
      "引数": {
        "args": "操作名の後の語",
        "defaultHousingCapacity": "住宅で容量を省略した時に使う定員（1 以上）",
        "verb": "使い方の文字に出す操作名（建設・増設）",
        "make": "読めた値から操作を作る関数（建物番号、区画番号、用途、期間ms、容量）"
      },
      "戻り値": { "ParseResult": "作られた操作、または理由" },
      "補足": ["容量を省略できるのは住宅だけ。語が四つで用途が住宅の時だけ、容量の省略として読む"]
    }
    */
    private fun placement(
        args: List<String>,
        defaultHousingCapacity: Int,
        verb: String,
        make: (BuildingId, PlotId, ZoneUse, Long, Int) -> Operation,
    ): ParseResult {
        val usage = "$verb <建物番号> <区画番号> <用途> <期間ms> <容量>（住宅は容量を省略できます）"
        // 語が四つで用途が住宅なら、容量の省略として読む
        val omitsCapacity = args.size == 4 && USES[args[2]] == ZoneUse.RESIDENTIAL
        if (args.size != 5 && !omitsCapacity) return badUsage(usage, args)
        val id = positive(args[0]) ?: return ParseRejected("建物の番号は 1 以上の整数です: ${args[0]}")
        val plot = positive(args[1]) ?: return ParseRejected("区画の番号は 1 以上の整数です: ${args[1]}")
        val use = USES[args[2]] ?: return ParseRejected("用途は 住宅・商業・工業・オフィス・学校 のいずれかです: ${args[2]}")
        val duration = args[3].toLongOrNull()?.takeIf { it >= 0L } ?: return ParseRejected("期間は 0 以上の整数（ミリ秒）です: ${args[3]}")
        val capacity = if (omitsCapacity) {
            defaultHousingCapacity
        } else {
            positive(args[4]) ?: return ParseRejected("容量は 1 以上の整数です: ${args[4]}")
        }
        return ParsedOperation(make(BuildingId(id.toLong()), PlotId(plot.toLong()), use, duration, capacity))
    }

    /*
    {
      "責務": { "removeRoad": "道路撤去の引数（始点と終点の x y）を読む" },
      "引数": { "args": "引数の語" },
      "戻り値": { "ParseResult": "撤去の操作、または理由" }
    }
    */
    private fun removeRoad(args: List<String>): ParseResult {
        if (args.size != 4) return badUsage("道路撤去 <x1> <y1> <x2> <y2>", args)
        val n = ints(args) ?: return badUsage("道路撤去 <x1> <y1> <x2> <y2>", args)
        return ParsedOperation(RemoveRoadOperation(CellPos(n[0], n[1]), CellPos(n[2], n[3])))
    }

    /*
    {
      "責務": { "removePlot": "区画撤去の引数（区画番号）を読む" },
      "引数": { "args": "引数の語" },
      "戻り値": { "ParseResult": "撤去の操作、または理由" }
    }
    */
    private fun removePlot(args: List<String>): ParseResult {
        if (args.size != 1) return badUsage("区画撤去 <区画番号>", args)
        val id = positive(args[0]) ?: return ParseRejected("区画番号は 1 以上の整数です: ${args[0]}")
        return ParsedOperation(RemovePlotOperation(PlotId(id.toLong())))
    }

    /*
    {
      "責務": { "evict": "退去の引数（建物番号）を読む" },
      "引数": { "args": "引数の語" },
      "戻り値": { "ParseResult": "退去の操作、または理由" }
    }
    */
    private fun evict(args: List<String>): ParseResult {
        if (args.size != 1) return badUsage("退去 <建物番号>", args)
        val id = positive(args[0]) ?: return ParseRejected("建物番号は 1 以上の整数です: ${args[0]}")
        return ParsedOperation(EvictOperation(BuildingId(id.toLong())))
    }

    /*
    {
      "責務": { "demolish": "撤去の引数（建物番号）を読む" },
      "引数": { "args": "操作名の後の語" },
      "戻り値": { "ParseResult": "撤去の操作、または理由" }
    }
    */
    private fun demolish(args: List<String>): ParseResult {
        if (args.size != 1) return badUsage("撤去 <建物番号>", args)
        val id = positive(args[0]) ?: return ParseRejected("建物番号は 1 以上の整数です: ${args[0]}")
        return ParsedOperation(DemolishOperation(BuildingId(id.toLong())))
    }

    /*
    {
      "責務": { "saveLoad": "保存または読込の引数（保存先の名前 1 語）を読む" },
      "引数": {
        "args": "操作名の後の語",
        "usage": "使い方文字列",
        "build": "名前から操作を作る関数"
      },
      "戻り値": { "ParseResult": "保存または読込の操作、または理由" }
    }
    */
    private fun saveLoad(args: List<String>, usage: String, build: (String) -> Operation): ParseResult {
        if (args.size != 1) return badUsage(usage, args)
        return ParsedOperation(build(args[0]))
    }

    /*
    {
      "責務": { "utility": "インフラの供給・需要・接続の操作を解析する" }
    }
    */
    private fun utility(args: List<String>): ParseResult {
        if (args.size != 4) return badUsage("インフラ <供給|需要|接続> <電力|上水|下水> <建物> <量または建物>", args)
        val kind = UTILITY_KINDS[args[1]] ?: return ParseRejected("不明なインフラです: ${args[1]}")
        val first = positive(args[2]) ?: return ParseRejected("建物番号は 1 以上の整数です: ${args[2]}")
        return when (args[0]) {
            "供給" -> nonNegativeLong(args[3])?.let { ParsedOperation(UtilitySupplyOperation(kind, BuildingId(first.toLong()), it)) }
                ?: ParseRejected("供給量は 0 以上の整数です: ${args[3]}")
            "需要" -> nonNegativeLong(args[3])?.let { ParsedOperation(UtilityDemandOperation(kind, BuildingId(first.toLong()), it)) }
                ?: ParseRejected("需要量は 0 以上の整数です: ${args[3]}")
            "接続" -> positive(args[3])?.let { ParsedOperation(UtilityConnectOperation(kind, BuildingId(first.toLong()), BuildingId(it.toLong()))) }
                ?: ParseRejected("接続先の建物番号は 1 以上の整数です: ${args[3]}")
            else -> ParseRejected("インフラの操作は 供給 / 需要 / 接続 です: ${args[0]}")
        }
    }

    /*
    {
      "責務": { "service": "公共サービスの能力・需要の操作を解析する" }
    }
    */
    private fun service(args: List<String>): ParseResult {
        if (args.isEmpty()) return badUsage("公共 <能力|需要> <医療|警察|消防|ごみ> ...", args)
        return when (args[0]) {
            "能力" -> serviceCapacity(args)
            "需要" -> serviceDemand(args)
            else -> ParseRejected("公共の操作は 能力 / 需要 です: ${args[0]}")
        }
    }

    /*
    {
      "責務": { "serviceCapacity": "公共サービス施設の能力設定を解析する" }
    }
    */
    private fun serviceCapacity(args: List<String>): ParseResult {
        if (args.size != 4) return badUsage("公共 能力 <医療|警察|消防|ごみ> <建物> <量>", args)
        val kind = SERVICE_KINDS[args[1]] ?: return ParseRejected("不明な公共サービスです: ${args[1]}")
        val id = positive(args[2]) ?: return ParseRejected("建物番号は 1 以上の整数です: ${args[2]}")
        val cap = nonNegativeLong(args[3]) ?: return ParseRejected("能力は 0 以上の整数です: ${args[3]}")
        return ParsedOperation(ServiceCapacityOperation(kind, BuildingId(id.toLong()), cap))
    }

    /*
    {
      "責務": { "serviceDemand": "公共サービスの需要設定を解析する" }
    }
    */
    private fun serviceDemand(args: List<String>): ParseResult {
        if (args.size != 3) return badUsage("公共 需要 <医療|警察|消防|ごみ> <量>", args)
        val kind = SERVICE_KINDS[args[1]] ?: return ParseRejected("不明な公共サービスです: ${args[1]}")
        val amount = nonNegativeLong(args[2]) ?: return ParseRejected("需要量は 0 以上の整数です: ${args[2]}")
        return ParsedOperation(ServiceDemandOperation(kind, amount))
    }

    /*
    {
      "責務": { "climate": "天候変更（季節と天候）を解析する" }
    }
    */
    private fun climate(args: List<String>): ParseResult {
        if (args.size != 2) return badUsage("天候 <春|夏|秋|冬> <晴|雨|雪|嵐>", args)
        val season = SEASONS[args[0]] ?: return ParseRejected("不明な季節です: ${args[0]}")
        val weather = WEATHERS[args[1]] ?: return ParseRejected("不明な天候です: ${args[1]}")
        return ParsedOperation(SetClimateOperation(season, weather))
    }

    /*
    {
      "責務": { "disaster": "災害の発生・復旧を解析する" }
    }
    */
    private fun disaster(args: List<String>): ParseResult {
        if (args.isEmpty()) return badUsage("災害 <発生|復旧> ...", args)
        return when (args[0]) {
            "発生" -> disasterTrigger(args)
            "復旧" -> disasterResolve(args)
            else -> ParseRejected("災害の操作は 発生 / 復旧 です: ${args[0]}")
        }
    }

    /*
    {
      "責務": { "disasterTrigger": "災害発生の引数を解析する" }
    }
    */
    private fun disasterTrigger(args: List<String>): ParseResult {
        if (args.size != 4) return badUsage("災害 発生 <洪水|地震|暴風> <ID> <深刻度>", args)
        val kind = DISASTERS[args[1]] ?: return ParseRejected("不明な災害です: ${args[1]}")
        val id = positive(args[2]) ?: return ParseRejected("災害IDは 1 以上の整数です: ${args[2]}")
        val severity = positive(args[3])?.takeIf { it in 1..100 }
            ?: return ParseRejected("深刻度は 1〜100 の整数です: ${args[3]}")
        return ParsedOperation(DisasterTriggerOperation(com.tomiya.citybuilder.process.DisasterId(id.toLong()), kind, severity))
    }

    /*
    {
      "責務": { "disasterResolve": "災害復旧の引数を解析する" }
    }
    */
    private fun disasterResolve(args: List<String>): ParseResult {
        if (args.size != 2) return badUsage("災害 復旧 <ID>", args)
        val id = positive(args[1]) ?: return ParseRejected("災害IDは 1 以上の整数です: ${args[1]}")
        return ParsedOperation(DisasterResolveOperation(com.tomiya.citybuilder.process.DisasterId(id.toLong())))
    }

    /*
    {
      "責務": { "resource": "資源の設定・採取を解析する" }
    }
    */
    private fun resource(args: List<String>): ParseResult {
        if (args.size != 4) return badUsage("資源 <設定|採取> <区画> <鉱石|石油|森林|農地> <量>", args)
        val plot = positive(args[1]) ?: return ParseRejected("区画番号は 1 以上の整数です: ${args[1]}")
        val kind = RESOURCES[args[2]] ?: return ParseRejected("不明な資源です: ${args[2]}")
        val amount = nonNegativeLong(args[3]) ?: return ParseRejected("資源量は 0 以上の整数です: ${args[3]}")
        return when (args[0]) {
            "設定" -> ParsedOperation(ResourceSetOperation(PlotId(plot.toLong()), kind, amount))
            "採取" -> ParsedOperation(ResourceExtractOperation(PlotId(plot.toLong()), kind, amount))
            else -> ParseRejected("資源の操作は 設定 / 採取 です: ${args[0]}")
        }
    }

    /*
    {
      "責務": { "trade": "貿易（輸入・輸出・来訪）を解析する" }
    }
    */
    private fun trade(args: List<String>): ParseResult {
        if (args.isEmpty()) return badUsage("貿易 <輸入|輸出|来訪> ...", args)
        return when (args[0]) {
            "輸入" -> tradeGood(args, isExport = false)
            "輸出" -> tradeGood(args, isExport = true)
            "来訪" -> tradeVisitors(args)
            else -> ParseRejected("貿易の操作は 輸入 / 輸出 / 来訪 です: ${args[0]}")
        }
    }

    /*
    {
      "責務": { "tradeGood": "輸出入の商品と数量を解析する" }
    }
    */
    private fun tradeGood(args: List<String>, isExport: Boolean): ParseResult {
        if (args.size != 3) return badUsage("貿易 <輸入|輸出> <食料|日用品|建材|燃料|工業材料> <量>", args)
        val good = GOODS[args[1]] ?: return ParseRejected("不明な商品です: ${args[1]}")
        val amount = nonNegativeLong(args[2]) ?: return ParseRejected("数量は 0 以上の整数です: ${args[2]}")
        return ParsedOperation(TradeOperation(isExport, good, amount))
    }

    /*
    {
      "責務": { "tradeVisitors": "来訪者数を解析する" }
    }
    */
    private fun tradeVisitors(args: List<String>): ParseResult {
        if (args.size != 2) return badUsage("貿易 来訪 <人数>", args)
        val count = nonNegativeLong(args[1]) ?: return ParseRejected("人数は 0 以上の整数です: ${args[1]}")
        return ParsedOperation(VisitorsOperation(count))
    }

    /*
    {
      "責務": { "district": "地区政策・建物割当を解析する" }
    }
    */
    private fun district(args: List<String>): ParseResult {
        if (args.isEmpty()) return badUsage("地区 <政策|割当> ...", args)
        return when (args[0]) {
            "政策" -> districtPolicy(args)
            "割当" -> districtAssign(args)
            else -> ParseRejected("地区の操作は 政策 / 割当 です: ${args[0]}")
        }
    }

    /*
    {
      "責務": { "districtPolicy": "地区政策の引数を解析する" }
    }
    */
    private fun districtPolicy(args: List<String>): ParseResult {
        if (args.size != 5) return badUsage("地区 政策 <ID> <税増減%> <環境0|1> <優先0|1>", args)
        val id = positive(args[1]) ?: return ParseRejected("地区IDは 1 以上の整数です: ${args[1]}")
        val tax = args[2].toIntOrNull() ?: return ParseRejected("税増減は整数です: ${args[2]}")
        val eco = flag(args[3]) ?: return ParseRejected("環境フラグは 0 または 1 です: ${args[3]}")
        val priority = flag(args[4]) ?: return ParseRejected("優先フラグは 0 または 1 です: ${args[4]}")
        return ParsedOperation(
            DistrictPolicyOperation(
                com.tomiya.citybuilder.process.DistrictId(id.toLong()),
                com.tomiya.citybuilder.process.DistrictPolicy(tax, eco, priority),
            ),
        )
    }

    /*
    {
      "責務": { "districtAssign": "建物の地区割当を解析する" }
    }
    */
    private fun districtAssign(args: List<String>): ParseResult {
        if (args.size != 3) return badUsage("地区 割当 <建物> <地区ID>", args)
        val building = positive(args[1]) ?: return ParseRejected("建物番号は 1 以上の整数です: ${args[1]}")
        val district = positive(args[2]) ?: return ParseRejected("地区IDは 1 以上の整数です: ${args[2]}")
        return ParsedOperation(
            DistrictAssignOperation(
                BuildingId(building.toLong()),
                com.tomiya.citybuilder.process.DistrictId(district.toLong()),
            ),
        )
    }

    /*
    {
      "責務": { "transit": "公共交通の路線登録を解析する" }
    }
    */
    private fun transit(args: List<String>): ParseResult {
        if (args.size != 5 || args[0] != "路線") return badUsage("交通 路線 <ID> <バス|鉄道> <定員> <停留所1,停留所2,...>", args)
        val id = positive(args[1]) ?: return ParseRejected("路線IDは 1 以上の整数です: ${args[1]}")
        val mode = TRANSIT_MODES[args[2]] ?: return ParseRejected("交通種別は バス / 鉄道 です: ${args[2]}")
        val cap = positive(args[3]) ?: return ParseRejected("定員は 1 以上の整数です: ${args[3]}")
        val stops = parseStops(args[4]) ?: return ParseRejected("停留所は 1 以上の整数をカンマ区切りで 2 つ以上指定してください: ${args[4]}")
        return runCatching {
            val line = com.tomiya.citybuilder.process.TransitLine(
                com.tomiya.citybuilder.process.TransitLineId(id.toLong()),
                mode,
                stops,
                cap,
            )
            ParsedOperation(TransitLineAddOperation(line))
        }.getOrElse { ParseRejected(it.message ?: "路線の指定が不正です") }
    }

    /*
    {
      "責務": { "parseStops": "カンマ区切りの停留所ID列を読む" }
    }
    */
    private fun parseStops(text: String): List<com.tomiya.citybuilder.process.TransitStopId>? {
        val parts = text.split(",")
        if (parts.size < 2) return null
        val ids = parts.map { positive(it) ?: return null }
        return ids.map { com.tomiya.citybuilder.process.TransitStopId(it.toLong()) }
    }

    /*
    {
      "責務": { "flag": "0/1 の文字列を真偽値へ変換する" }
    }
    */
    private fun flag(word: String): Boolean? = when (word) {
        "0" -> false
        "1" -> true
        else -> null
    }

    /*
    {
      "責務": { "nonNegativeLong": "0 以上の整数の語を読む" }
    }
    */
    private fun nonNegativeLong(word: String): Long? = word.toLongOrNull()?.takeIf { it >= 0L }

    /*
    {
      "責務": { "advance": "時刻の引数（ミリ秒）を読む" },
      "引数": { "args": "操作名の後の語" },
      "戻り値": { "ParseResult": "時刻の操作、または理由" }
    }
    */
    private fun advance(args: List<String>): ParseResult {
        if (args.size != 1) return badUsage("時刻 <ミリ秒> または 時刻 <歩数>歩", args)
        if (args[0].endsWith("歩")) {
            val steps = args[0].dropLast(1).toLongOrNull()?.takeIf { it >= 1L }
                ?: return ParseRejected("歩数は 1 以上の整数です: ${args[0]}")
            return ParsedOperation(AdvanceStepsOperation(steps))
        }
        val ms = args[0].toLongOrNull()?.takeIf { it >= 0L } ?: return ParseRejected("時刻は 0 以上の整数（ミリ秒）です: ${args[0]}")
        return ParsedOperation(AdvanceOperation(ms))
    }

    /*
    {
      "責務": { "view": "視点の一行を ViewCommandParser で解析し、視点の操作へ直す" },
      "引数": { "line": "利用者が入力した一行（先頭の語は「視点」）" },
      "戻り値": { "ParseResult": "視点の操作、または理由" },
      "副作用": { "なし": "状態を変えない" }
    }
    */
    private fun view(line: String): ParseResult = when (val result = ViewCommandParser.parse(line)) {
        is ViewCommandParsed -> ParsedOperation(ViewOperation(result.command))
        is ViewCommandRejected -> ParseRejected(result.reason)
    }

    /*
    {
      "責務": { "exact": "引数のない操作（経済・状態・ヘルプ）を確かめる" },
      "引数": { "args": "操作名の後の語", "op": "引数がない時の操作", "name": "操作名" },
      "戻り値": { "ParseResult": "操作、または引数があった時の理由" }
    }
    */
    private fun exact(args: List<String>, op: Operation, name: String): ParseResult =
        if (args.isEmpty()) ParsedOperation(op) else ParseRejected("$name は引数を取りません")

    /*
    {
      "責務": { "badUsage": "形が違う時の使い方の理由を作る" },
      "引数": { "form": "正しい形", "args": "受け取った語" },
      "戻り値": { "ParseResult": "使い方を含む拒否" }
    }
    */
    private fun badUsage(form: String, args: List<String>): ParseRejected =
        ParseRejected("使い方: $form（受け取った引数は ${args.size} 個です）")

    /*
    {
      "責務": { "ints": "全ての語を十進の整数に直す" },
      "引数": { "args": "語の並び" },
      "戻り値": { "List<Int>?": "全て整数なら並び、一つでも違えば null" }
    }
    */
    private fun ints(args: List<String>): List<Int>? {
        return args.map { it.toIntOrNull() ?: return null }
    }

    /*
    {
      "責務": { "positive": "1以上の整数の語を読む" },
      "引数": { "word": "語" },
      "戻り値": { "Int?": "1以上の整数、または null" }
    }
    */
    private fun positive(word: String): Int? = word.toIntOrNull()?.takeIf { it >= 1 }

    // 区画の一辺の上限（セル）。CLI の一行で極端に大きい矩形を作らないための入力の上限
    private const val MAX_PLOT_SIDE = 64L

    private val SEPARATOR = Regex("[\\s　]+")
    private const val HELP_HINT = "操作: 道路 区画 用途 建設 増設 退去 撤去 道路撤去 区画撤去 経済 時刻 状態 保存 読込 ヘルプ（ヘルプ で書き方）"
    private val USES = mapOf(
        "住宅" to ZoneUse.RESIDENTIAL,
        "商業" to ZoneUse.COMMERCIAL,
        "工業" to ZoneUse.INDUSTRIAL,
        "オフィス" to ZoneUse.OFFICE,
        "学校" to ZoneUse.SCHOOL,
    )
    private val UTILITY_KINDS = mapOf(
        "電力" to com.tomiya.citybuilder.process.UtilityKind.POWER,
        "上水" to com.tomiya.citybuilder.process.UtilityKind.WATER,
        "下水" to com.tomiya.citybuilder.process.UtilityKind.SEWAGE,
    )
    private val SERVICE_KINDS = mapOf(
        "医療" to com.tomiya.citybuilder.process.PublicServiceKind.HEALTH,
        "警察" to com.tomiya.citybuilder.process.PublicServiceKind.POLICE,
        "消防" to com.tomiya.citybuilder.process.PublicServiceKind.FIRE,
        "ごみ" to com.tomiya.citybuilder.process.PublicServiceKind.WASTE,
    )
    private val SEASONS = mapOf(
        "春" to com.tomiya.citybuilder.process.Season.SPRING,
        "夏" to com.tomiya.citybuilder.process.Season.SUMMER,
        "秋" to com.tomiya.citybuilder.process.Season.AUTUMN,
        "冬" to com.tomiya.citybuilder.process.Season.WINTER,
    )
    private val WEATHERS = mapOf(
        "晴" to com.tomiya.citybuilder.process.WeatherKind.CLEAR,
        "雨" to com.tomiya.citybuilder.process.WeatherKind.RAIN,
        "雪" to com.tomiya.citybuilder.process.WeatherKind.SNOW,
        "嵐" to com.tomiya.citybuilder.process.WeatherKind.STORM,
    )
    private val DISASTERS = mapOf(
        "洪水" to com.tomiya.citybuilder.process.DisasterKind.FLOOD,
        "地震" to com.tomiya.citybuilder.process.DisasterKind.EARTHQUAKE,
        "暴風" to com.tomiya.citybuilder.process.DisasterKind.STORM,
    )
    private val RESOURCES = mapOf(
        "鉱石" to com.tomiya.citybuilder.process.ResourceKind.ORE,
        "石油" to com.tomiya.citybuilder.process.ResourceKind.OIL,
        "森林" to com.tomiya.citybuilder.process.ResourceKind.FOREST,
        "農地" to com.tomiya.citybuilder.process.ResourceKind.FERTILE_LAND,
    )
    private val GOODS = mapOf(
        "食料" to com.tomiya.citybuilder.process.GoodCategory.FOOD,
        "日用品" to com.tomiya.citybuilder.process.GoodCategory.DAILY_GOODS,
        "建材" to com.tomiya.citybuilder.process.GoodCategory.BUILDING_MATERIAL,
        "燃料" to com.tomiya.citybuilder.process.GoodCategory.FUEL,
        "工業材料" to com.tomiya.citybuilder.process.GoodCategory.INDUSTRIAL_MATERIAL,
    )
    private val TRANSIT_MODES = mapOf(
        "バス" to com.tomiya.citybuilder.process.TransitMode.BUS,
        "鉄道" to com.tomiya.citybuilder.process.TransitMode.RAIL,
    )
}
