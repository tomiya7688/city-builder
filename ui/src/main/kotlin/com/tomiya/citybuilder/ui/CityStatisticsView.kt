package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.Building
import com.tomiya.citybuilder.process.BuildingState
import com.tomiya.citybuilder.process.BuildingLifecycle
import com.tomiya.citybuilder.process.CityServices
import com.tomiya.citybuilder.process.CityUtilities
import com.tomiya.citybuilder.process.CommercialDemand
import com.tomiya.citybuilder.process.DemandReport
import com.tomiya.citybuilder.process.EmploymentRegistry
import com.tomiya.citybuilder.process.GoodCategory
import com.tomiya.citybuilder.process.PublicServiceKind
import com.tomiya.citybuilder.process.ResidentialDemand
import com.tomiya.citybuilder.process.HouseholdRegistry
import com.tomiya.citybuilder.process.Treasury
import com.tomiya.citybuilder.process.UtilityKind
import com.tomiya.citybuilder.process.ZoneUse

/*
{
  "責務": { "CityStatisticsView": "建物・住民・世帯・住宅の空き・雇用・資金を、表示用の文字の表にまとめる（読み取りのみ）" },
  "フィールド": {
    "lifecycle": "建物の状態（参照のみ）",
    "households": "世帯の構成（参照のみ）",
    "demand": "住宅の空きと雇用の指標（参照のみ）",
    "treasury": "資金（参照のみ）",
    "residential": "住宅の需要（参照のみ。無ければ需要の行は出さない）",
    "commercial": "商業の需要（参照のみ。無ければ商業の需要の行は出さない）",
    "employment": "勤務先の登録（参照のみ。無ければ就業数と雇用の空きの行は出さない）"
  },
  "処理": ["用途ごとに状態別の建物数を集計する", "住民・世帯・住宅の空き・雇用・資金を集計する", "就業数と雇用の空きを勤務先の登録から取る", "集計の結果を行の文字列に整える"],
  "副作用": {},
  "補足": ["統計は表示のための計算であり、都市の状態を変えない", "数はProcessの状態から毎回数える", "集計と整形は別の関数に分けている"]
}
*/
final class CityStatisticsView(
    private val lifecycle: BuildingLifecycle,
    private val households: HouseholdRegistry,
    private val demand: DemandReport,
    private val treasury: Treasury,
    private val residential: ResidentialDemand? = null,
    private val commercial: CommercialDemand? = null,
    private val employment: EmploymentRegistry? = null,
    private val utilities: CityUtilities? = null,
    private val services: CityServices? = null,
) {

    /*
    {
      "責務": { "render": "統計を行の文字列にする（集計と整形を組み合わせるだけ）" },
      "処理": ["建物を一度だけ取り出す", "用途ごとに集計して整形する", "合計を集計して整形する"],
      "戻り値": { "text": "改行で区切った統計の文字列" }
    }
    */
    fun render(): String {
        val buildings = lifecycle.exportBuildings()
        val useLines = ZoneUse.entries.map { formatUse(countUse(it, buildings)) }
        val demandLines = residential?.let { listOf(formatResidentialDemand(it)) } ?: emptyList()
        val commercialLines = commercial?.let { model -> GoodCategory.entries.map { formatCommercialDemand(model, it) } } ?: emptyList()
        val employmentLines = employment?.let { formatEmployment(it) } ?: emptyList()
        val utilityLines = utilities?.let { formatUtilities(it) } ?: emptyList()
        val serviceLines = services?.let { formatServices(it) } ?: emptyList()
        // 見出しで「建物」と「人口と経済」を区切り、数字の行を読みやすくする
        val lines = listOf("建物") + useLines + listOf("人口と経済") + formatTotals(countTotals(buildings)) + employmentLines + utilityLines + serviceLines + demandLines + commercialLines
        // 上限行数を超えた分は、最後の行で「…ほか N 行」にまとめる
        return limitLines(lines).joinToString("\n")
    }

    /*
    {
      "責務": { "limitLines": "行の一覧を上限行数までに収め、超えた分を最後の行で省略を示す（整形のみ）" },
      "処理": ["上限以下ならそのまま返す", "超えた時は先頭から上限行数マイナス一行を残す", "残した行の後ろに、省いた行数の「…ほか N 行」を一行付ける"],
      "引数": { "lines": "統計の行の一覧" },
      "戻り値": { "lines": "上限行数以下に収めた行の一覧" },
      "副作用": "なし",
      "エラー": {},
      "補足": ["上限行数は MAX_LINES（既定 20 行）", "省略の行も上限行数の一行に数える"]
    }
    */
    internal fun limitLines(lines: List<String>): List<String> {
        if (lines.size <= MAX_LINES) return lines
        // 最後の一行は省略の文に使うため、残す行は上限より一つ少なくする
        val shown = lines.take(MAX_LINES - 1)
        return shown + "…ほか ${lines.size - shown.size} 行"
    }

    /*
    {
      "責務": { "companion": "統計の上限行数を持つ（定数のみ）" },
      "フィールド": { "MAX_LINES": "統計の表示の上限行数（既定 20 行。需要と雇用を含む全行数に合わせた値）" },
      "補足": ["上限行数を超えた行は省略し、最後の行に省いた行数を示す"]
    }
    */
    companion object {
        // 統計の表示の上限行数。超えた分は最後の行で「…ほか N 行」にする
        const val MAX_LINES: Int = 20
    }

    /*
    {
      "責務": { "countUse": "一つの用途の状態ごとの件数を数える（集計のみ）" },
      "処理": ["その用途の建物を状態ごとに数える"],
      "引数": { "use": "用途", "buildings": "建物の一覧" },
      "戻り値": { "counts": "用途と状態ごとの件数" }
    }
    */
    private fun countUse(use: ZoneUse, buildings: List<Building>): UseCounts {
        val mine = buildings.filter { it.use == use }
        fun count(state: BuildingState): Int = mine.count { it.state == state }
        return UseCounts(
            use = use,
            operating = count(BuildingState.OPERATING),
            underConstruction = count(BuildingState.UNDER_CONSTRUCTION),
            demolishing = count(BuildingState.DEMOLISHING),
            vacant = count(BuildingState.VACANT),
            abandoned = count(BuildingState.ABANDONED),
        )
    }

    /*
    {
      "責務": { "countTotals": "住民・世帯・住宅の空き・雇用・資金を集計する（整形はしない）" },
      "処理": ["住民数を建物の住民から数える", "世帯数・住宅の空き・雇用・資金を各指標から取る"],
      "引数": { "buildings": "建物の一覧" },
      "戻り値": { "totals": "合計の値" }
    }
    */
    private fun countTotals(buildings: List<Building>): Totals = Totals(
        residents = buildings.sumOf { it.residents.size },
        households = households.exportHouseholds().size,
        housingVacancy = demand.housingVacancy(),
        jobs = demand.jobs(),
        treasury = treasury.balance(),
    )

    /*
    {
      "責務": { "formatUse": "一つの用途の集計を、一行の文字列にする（整形のみ）" },
      "処理": ["用途の表示名と、状態ごとの件数を並べる"],
      "引数": { "counts": "用途と状態ごとの件数" },
      "戻り値": { "line": "一行の文字列" }
    }
    */
    private fun formatUse(counts: UseCounts): String {
        // 0 の項目は省き、必要な項目だけを並べて行を短くする
        val extras = listOf(
            "建設" to counts.underConstruction,
            "撤去" to counts.demolishing,
            "空室" to counts.vacant,
            "放棄" to counts.abandoned,
        ).filter { it.second > 0 }.map { "${it.first} ${it.second}" }
        return (listOf("${useLabel(counts.use)}  稼働 ${counts.operating}") + extras).joinToString("  ")
    }

    /*
    {
      "責務": { "formatTotals": "合計の値を、行の文字列の一覧にする（整形のみ）" },
      "処理": ["住民・世帯・住宅の空き・雇用・資金をそれぞれ一行にする"],
      "引数": { "totals": "合計の値" },
      "戻り値": { "lines": "合計の行" }
    }
    */
    private fun formatTotals(totals: Totals): List<String> = listOf(
        "住民: ${totals.residents} 人",
        "世帯: ${totals.households} 世帯",
        "住宅の空き: ${totals.housingVacancy} 戸",
        "雇用: ${totals.jobs} 人分",
        "資金: ${totals.treasury}",
    )

    /*
    {
      "責務": { "formatEmployment": "就業数と雇用の空きを、行の文字列の一覧にする（整形のみ）" },
      "処理": ["勤務先の登録から就業数（勤務先が決まっている住民の数）を数える", "雇用の空きを勤務先の登録から取る", "二つをそれぞれ一行にする"],
      "引数": { "employment": "勤務先の登録（参照のみ）" },
      "戻り値": { "lines": "就業数と雇用の空きの行" },
      "副作用": "なし",
      "エラー": {},
      "補足": ["値は EmploymentRegistry の既存の問い合わせだけを使い、新しい計算は持たない"]
    }
    */
    private fun formatEmployment(employment: EmploymentRegistry): List<String> = listOf(
        "就業数: ${employment.exportWorkplaces().size} 人",
        "雇用の空き: ${employment.vacantJobs()} 人分",
    )

    /*
    {
      "責務": { "formatUtilities": "電力・上水・下水の供給・需要・不足・停止建物数を表示行にする（整形のみ）" },
      "引数": { "utilities": "都市インフラ（参照のみ）" },
      "戻り値": { "List<String>": "系統ごとの一行表示" }
    }
    */
    private fun formatUtilities(utilities: CityUtilities): List<String> {
        val parts = UtilityKind.entries.map { kind ->
            val s = utilities.summary(kind)
            "${utilityShortLabel(kind)}${s.totalSupply}/${s.totalDemand}"
        }
        return listOf("インフラ: " + parts.joinToString(" "))
    }

    /*
    {
      "責務": { "utilityShortLabel": "インフラ種類の短い日本語表示名を返す" },
      "引数": { "kind": "インフラ種類" },
      "戻り値": { "String": "短い表示名" }
    }
    */
    private fun utilityShortLabel(kind: UtilityKind): String = when (kind) {
        UtilityKind.POWER -> "電"
        UtilityKind.WATER -> "水"
        UtilityKind.SEWAGE -> "下"
    }

    /*
    {
      "責務": { "formatServices": "医療・警察・消防・ごみ収集の充足状態を 1 行の表示にまとめる（整形のみ）" },
      "引数": { "services": "公共サービス（参照のみ）" },
      "戻り値": { "List<String>": "公共サービスの 1 行表示" }
    }
    */
    private fun formatServices(services: CityServices): List<String> {
        val parts = services.allStatuses().map { s ->
            "${serviceShortLabel(s.kind)}${s.totalCapacity}/${s.totalDemand}"
        }
        return listOf("公共: " + parts.joinToString(" "))
    }

    /*
    {
      "責務": { "serviceShortLabel": "公共サービス種類の短い日本語表示名を返す" },
      "引数": { "kind": "サービス種類" },
      "戻り値": { "String": "短い表示名" }
    }
    */
    private fun serviceShortLabel(kind: PublicServiceKind): String = when (kind) {
        PublicServiceKind.HEALTH -> "医"
        PublicServiceKind.POLICE -> "警"
        PublicServiceKind.FIRE -> "消"
        PublicServiceKind.WASTE -> "ご"
    }

    /*
    {
      "責務": { "formatResidentialDemand": "住宅の需要バーと理由を一行の文字列にする（整形のみ）" },
      "処理": ["需要の指標から需要バーと理由を求め、一行にする"],
      "引数": { "model": "住宅の需要の計算" },
      "戻り値": { "line": "住宅の需要の行" }
    }
    */
    private fun formatResidentialDemand(model: ResidentialDemand): String =
        "住宅の需要: ${model.bar(demand)} / 100（${model.reason(demand)}）"

    /*
    {
      "責務": { "formatCommercialDemand": "商品の商業の需要バーと理由を一行の文字列にする（整形のみ）" },
      "処理": ["商品の需要バーと理由を求め、一行にする"],
      "引数": { "model": "商業の需要の計算", "good": "商品" },
      "戻り値": { "line": "商業の需要の行" }
    }
    */
    private fun formatCommercialDemand(model: CommercialDemand, good: GoodCategory): String =
        "商業の需要（${goodLabel(good)}）: ${model.bar(good)} / 100（${model.reason(good)}）"

    /*
    {
      "責務": { "goodLabel": "商品の表示名を返す" },
      "処理": ["商品ごとの日本語の名前を返す"],
      "引数": { "good": "表示する商品の区分" },
      "戻り値": { "String": "商品の表示名" },
      "副作用": "なし",
      "エラー": {},
      "補足": ["商品区分は網羅している（when が全分岐を持つ）"]
    }
    */
    private fun goodLabel(good: GoodCategory): String = when (good) {
        GoodCategory.FOOD -> "食料"
        GoodCategory.DAILY_GOODS -> "日用品"
        GoodCategory.BUILDING_MATERIAL -> "建材"
        GoodCategory.FUEL -> "燃料"
        GoodCategory.INDUSTRIAL_MATERIAL -> "工業素材"
    }

    /*
    {
      "責務": { "useLabel": "区画の用途の表示名を返す" },
      "処理": ["用途ごとの日本語の名前を返す"],
      "引数": { "use": "表示する区画の用途" },
      "戻り値": { "String": "用途の表示名" },
      "副作用": "なし",
      "補足": ["学校を含め、用途を網羅している（when が全分岐を持つ）"]
    }
    */
    private fun useLabel(use: ZoneUse): String = when (use) {
        ZoneUse.RESIDENTIAL -> "住宅"
        ZoneUse.COMMERCIAL -> "商業"
        ZoneUse.INDUSTRIAL -> "工業"
        ZoneUse.OFFICE -> "オフィス"
        ZoneUse.SCHOOL -> "学校"
    }

    /*
    {
      "責務": { "UseCounts": "一つの用途の、状態ごとの建物数の集計値" },
      "フィールド": {
        "use": "用途",
        "operating": "稼働中の数",
        "underConstruction": "建設中の数",
        "demolishing": "撤去中の数",
        "vacant": "空室の数",
        "abandoned": "放棄の数"
      },
      "補足": ["表示には使わず、集計と整形の間の値として使う"]
    }
    */
    private final data class UseCounts(
        val use: ZoneUse,
        val operating: Int,
        val underConstruction: Int,
        val demolishing: Int,
        val vacant: Int,
        val abandoned: Int,
    )

    /*
    {
      "責務": { "Totals": "都市全体の合計の値" },
      "フィールド": {
        "residents": "住民の総数",
        "households": "世帯数",
        "housingVacancy": "住宅の空き",
        "jobs": "雇用の数",
        "treasury": "資金"
      },
      "補足": ["表示には使わず、集計と整形の間の値として使う"]
    }
    */
    private final data class Totals(
        val residents: Int,
        val households: Int,
        val housingVacancy: Int,
        val jobs: Int,
        val treasury: Long,
    )
}
