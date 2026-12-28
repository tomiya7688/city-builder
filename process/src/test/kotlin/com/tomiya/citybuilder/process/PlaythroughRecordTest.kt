package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

// 遊びの記録: LongRunEconomyTest と同じ開始手順（既定の設定・同じ道路と建設）で都市を進め、各期の後の資金・住民・住宅・空室・失業・雇用を JSON に書き出す（AI を使わない）。
// 書き出した JSON は tools/gameplay/design_score.py の入力になる（形式は tools/gameplay/examples/sample_playthrough.json と同じ）
/*
{
  "責務": {
    "PlaythroughRecordTest": "標準の開始手順で期を進め、期ごとの状態を ../tools/gameplay/out/playthrough.json に書き出す"
  },
  "補足": [
    "一期間 = 既定の財政の期間（config/city-builder.balance.example の値）",
    "進める期間は 30 回（LongRunEconomyTest と同じ）",
    "書き出し先はテストの作業ディレクトリ process/ 基準の ../tools/gameplay/out/（無ければ作る）"
  ]
}
*/
final class PlaythroughRecordTest {

    /*
    {
      "責務": { "defaultBalance": "既定の設定ファイルから、都市のバランスの値を読む" },
      "処理": [
        "環境変数 CITY_BALANCE_FILE があれば、そのパスの設定ファイルを読む（空や未設定なら既定のパス）",
        "既定のパスは config/city-builder.balance.example（process/ から見て ../config）",
        "CityBalanceReader で値にする"
      ],
      "戻り値": { "balance": "既定の設定の値（環境変数があればその設定の値）" },
      "補足": ["テストの作業ディレクトリは process/ なので、既定の設定は ../config から読む（LongRunEconomyTest と同じ）"]
    }
    */
    private fun defaultBalance(): CityBalance {
        val path = System.getenv("CITY_BALANCE_FILE")?.takeIf { it.isNotBlank() } ?: "../config/city-builder.balance.example"
        val text = File(path).readText(Charsets.UTF_8)
        return CityBalanceReader.parse(text)
    }

    /*
    {
      "責務": { "buildOpening": "道路を引き、住宅二棟と商業一棟を建てる（LongRunEconomyTest と同じ開始手順）。住宅の定員は都市の既定の定員に合わせる。増設がある時は道路を延ばす" },
      "処理": [
        "住宅と商業の数を決める（引数の値。既定は環境変数 CITY_OPENING_RESIDENTIAL（既定 2）と CITY_OPENING_COMMERCIAL（既定 1））",
        "道路の終点 x を roadEndX で決め、道路を一本引く（増設が無ければ 20 のまま）",
        "住宅の区画を置いて用途を決め、建設を始める（定員は city.housingCapacity）。二つ目までは区画の番号 1, 2、それ以降は 10 から",
        "商業の区画を置いて用途を決め、建設を始める（定員は従来どおり 4）。一つ目は区画の番号 3、それ以降は 30 から",
        "敷地の横の位置は 3, 6, 9 ... の順（住宅を先に、次に商業）。道路の終点 x を超える敷地は置かず、試験を失敗させる"
      ],
      "引数": {
        "city": "操作の対象の都市",
        "residential": "開始手順の住宅の数（既定は環境変数から）",
        "commercial": "開始手順の商業の数（既定は環境変数から）",
        "expansion": "増設の数（既定は expansionCount の値。道路の延ばし方に使う）"
      },
      "戻り値": { "openingIds": "開始手順で使った区画・建物の番号の集まり（増設の番号を決めるために使う）" },
      "副作用": { "city": "道路・区画・用途・建設の操作で都市の状態を変える" },
      "エラー": { "AssertionError": "道路が引けない、または建物の数が多すぎて敷地が道路の終点 x を超える（理由を含める）" }
    }
    */
    private fun buildOpening(
        city: CityWorld,
        residential: Int = openingCount("CITY_OPENING_RESIDENTIAL", 2),
        commercial: Int = openingCount("CITY_OPENING_COMMERCIAL", 1),
        expansion: Int = expansionCount(),
    ): List<Long> {
        val slots = residential + commercial
        val roadEnd = roadEndX(slots, expansion)
        assertTrue(city.commands.placeRoad(CellPos(0, 5), CellPos(roadEnd, 5)).ok, "道路を引けません")
        // 最後の敷地（幅 2）が道路の終点 x を超えないこと。超える時は一つも置かずに失敗させる
        assertTrue(slots == 0 || 3 + 3 * (slots - 1) + 2 <= roadEnd, "開始手順の建物が多すぎます（住宅 $residential・商業 $commercial）。敷地が道路の x $roadEnd を超えます")
        var index = 0
        for (i in 0 until residential) {
            val id = residentialPlotId(i)
            placeAndBuild(city, plot = id, rectX = slotRectX(index), use = ZoneUse.RESIDENTIAL, building = id, capacity = city.housingCapacity)
            index++
        }
        for (i in 0 until commercial) {
            val id = commercialPlotId(i)
            placeAndBuild(city, plot = id, rectX = slotRectX(index), use = ZoneUse.COMMERCIAL, building = id, capacity = 4)
            index++
        }
        return openingPlotIds(residential, commercial)
    }

    /*
    {
      "責務": { "openingCount": "環境変数から開始手順の建物の数を読む（未設定・空・数でない・負の数は既定の数）" },
      "処理": [
        "環境変数の値を前後の空白を除いて整数に変える",
        "整数に変えられ、0 以上ならその値を返す",
        "それ以外は既定の数を返す"
      ],
      "引数": {
        "name": "環境変数の名前",
        "default": "既定の数"
      },
      "戻り値": { "count": "建物の数（環境変数の値、または既定の数）" },
      "副作用": {},
      "補足": ["環境変数が無い時は既定の数を返すので、既定の動きは今と同じ"]
    }
    */
    private fun openingCount(name: String, default: Int): Int =
        System.getenv(name)?.trim()?.toIntOrNull()?.takeIf { it >= 0 } ?: default

    /*
    {
      "責務": { "residentialPlotId": "住宅の i 番目（0 始まり）の区画の番号を返す（最初の二つは 1, 2、それ以降は 10 から）" },
      "引数": { "i": "住宅の並びの番号（0 始まり）" },
      "戻り値": { "id": "区画と建物の番号（同じ値）" },
      "副作用": {},
      "補足": ["開始手順の住宅の番号の決め方の一か所にまとめる（buildOpening と番号の集まりで同じ値を使う）"]
    }
    */
    private fun residentialPlotId(i: Int): Long = if (i < 2) i + 1L else 10L + (i - 2)

    /*
    {
      "責務": { "commercialPlotId": "商業の i 番目（0 始まり）の区画の番号を返す（最初は 3、それ以降は 30 から）" },
      "引数": { "i": "商業の並びの番号（0 始まり）" },
      "戻り値": { "id": "区画と建物の番号（同じ値）" },
      "副作用": {},
      "補足": ["開始手順の商業の番号の決め方の一か所にまとめる"]
    }
    */
    private fun commercialPlotId(i: Int): Long = if (i == 0) 3L else 30L + (i - 1)

    /*
    {
      "責務": { "openingPlotIds": "開始手順で使う区画・建物の番号の集まりを、住宅と商業の数から求める" },
      "処理": ["住宅の番号を並びの順に集める", "商業の番号を並びの順に集める", "住宅の番号を先に、商業の番号を後に続けて返す"],
      "引数": {
        "residential": "住宅の数",
        "commercial": "商業の数"
      },
      "戻り値": { "ids": "開始手順で使う番号（住宅が先、商業が後）" },
      "副作用": {},
      "補足": ["buildOpening が使う番号と同じ集まりになる"]
    }
    */
    private fun openingPlotIds(residential: Int, commercial: Int): List<Long> =
        (0 until residential).map { residentialPlotId(it) } + (0 until commercial).map { commercialPlotId(it) }

    /*
    {
      "責務": { "expansionBaseId": "増設の区画と建物の番号の始まりを、開始手順で使った番号の最大値の次にする（開始手順と重ならない）" },
      "処理": ["開始手順の番号が無ければ 1 を返す", "あれば、その最大値に 1 を足して返す"],
      "引数": { "openingIds": "開始手順で使った番号の集まり" },
      "戻り値": { "base": "増設の番号の始まり" },
      "副作用": {},
      "補足": ["既定の開始手順（番号 1, 2, 3）では 4 になる", "開始手順の建物が増えても、最大値に追従するので重ならない"]
    }
    */
    private fun expansionBaseId(openingIds: List<Long>): Long = (openingIds.maxOrNull() ?: 0L) + 1L

    /*
    {
      "責務": { "slotRectX": "開始手順と増設の敷地の左上の横の位置を、並びの番号から決める（幅 2、間隔 3）" },
      "引数": { "index": "敷地の並びの番号（0 始まり）" },
      "戻り値": { "x": "敷地の左上の横の位置（3 + 3 × index）" },
      "副作用": {},
      "補足": ["並びの番号 index の敷地は x から x + 1 を使うので、次の番号の敷地（x + 3）と重ならない"]
    }
    */
    private fun slotRectX(index: Int): Int = 3 + 3 * index

    /*
    {
      "責務": { "placeAndBuild": "道路に接する敷地を一つ置き、用途を決めて建設を始め、その結果が成功であることを確かめる" },
      "処理": ["敷地を置く（幅 2、高さ 2、道路の一段下）", "用途を決める", "建設を始める（期間 5000 ミリ秒、容量は引数の capacity）"],
      "引数": {
        "city": "操作の対象の都市",
        "plot": "敷地の番号",
        "rectX": "敷地の左上の横の位置",
        "use": "用途",
        "building": "建物の番号",
        "capacity": "建物の定員（住宅は都市の既定の定員、それ以外は 4）"
      },
      "副作用": { "city": "敷地・用途・建物の状態を変える" },
      "エラー": { "AssertionError": "いずれかの操作が拒否された（理由を含める）" }
    }
    */
    private fun placeAndBuild(city: CityWorld, plot: Long, rectX: Int, use: ZoneUse, building: Long, capacity: Int) {
        val placed = city.commands.placePlot(PlotId(plot), PlotRect(CellPos(rectX, 6), 2, 2))
        assertTrue(placed.ok, "区画 $plot を置けません: ${placed.reason}")
        val zoned = city.commands.zonePlot(PlotId(plot), use)
        assertTrue(zoned.ok, "区画 $plot の用途を決められません: ${zoned.reason}")
        val started = city.commands.startBuilding(BuildingId(building), PlotId(plot), use, 5_000L, capacity)
        assertTrue(started.ok, "建物 $building を建てられません: ${started.reason}")
    }

    /*
    {
      "責務": { "expansionCount": "環境変数 CITY_EXPANSION から増設の数の上限を読む（未設定・空・数でない・0 以下は 0）" },
      "処理": [
        "環境変数の値を前後の空白を除いて整数に変える",
        "整数に変えられ、1 以上ならその値を返す",
        "それ以外は 0 を返す（増設をしない。既定の動き）"
      ],
      "戻り値": { "count": "増設の数の上限（0 なら増設をしない）" },
      "副作用": {},
      "補足": ["既定の 0 では増設の操作を一度も呼ばないので、出力は今と同じ"]
    }
    */
    private fun expansionCount(): Int =
        System.getenv("CITY_EXPANSION")?.trim()?.toIntOrNull()?.takeIf { it >= 1 } ?: 0

    // 増設が無い時の道路の終点 x（従来どおりの値）
    private val roadEndXDefault: Int = 20

    /*
    {
      "責務": { "roadEndX": "道路の終点 x を、開始手順の敷地の数と増設の数から決める（増設が無ければ従来どおり 20）" },
      "処理": [
        "増設が 1 未満なら、既定の終点 20 を返す",
        "増設の最後の区画の右の端（slotRectX(openingSlots) + 3 × (expansion − 1) + 2）を求める",
        "既定の終点 20 と、その右の端の大きい方を返す（増設の区画が道路の内側に収まる）"
      ],
      "引数": {
        "openingSlots": "開始手順の敷地の数（住宅と商業の合計）",
        "expansion": "増設の数（CITY_EXPANSION の値）"
      },
      "戻り値": { "x": "道路の終点の x" },
      "副作用": {},
      "補足": ["増設が 0 の時は 20 のまま、既定の出力は今と同じ", "右の端が終点と同じ位置なら内側とみなす（既存の検査と同じ条件）"]
    }
    */
    private fun roadEndX(openingSlots: Int, expansion: Int): Int {
        if (expansion < 1) return roadEndXDefault
        val lastExpansionRight = slotRectX(openingSlots) + 3 * (expansion - 1) + 2
        return maxOf(roadEndXDefault, lastExpansionRight)
    }

    /*
    {
      "責務": { "placeExpansionPlots": "増設に使う住宅の区画を、開始手順の区画と重ならない場所に置き、用途を住宅にしておく（建物はまだ建てない）" },
      "処理": [
        "数が 0 なら何もしない",
        "区画の横の位置は slotRectX（開始手順の建物の数を並びの番号とし、既定の開始手順では 12）から 3 ずつ",
        "区画の番号は expansionBaseId（開始手順の番号の最大値の次）から 1 ずつ（開始手順の番号と重ならない）",
        "区画を置き、用途を住宅にする",
        "最後の区画が道路の終点 x（roadEnd）を超える時は一つも置かずに失敗させる"
      ],
      "引数": {
        "city": "操作の対象の都市",
        "count": "増設に使う区画の数（CITY_EXPANSION の値）",
        "openingIds": "開始手順で使った区画・建物の番号の集まり（buildOpening の戻り値）",
        "roadEnd": "道路の終点 x（roadEndX の値。buildOpening が引いた道路と同じ）"
      },
      "戻り値": { "plots": "置いた区画の番号（増設を試す順）" },
      "副作用": { "city": "区画と用途の状態を変える（建物は建てない）" },
      "エラー": { "AssertionError": "区画が置けない、用途が決まらない、または区画が道路の終点 x を超える（理由を含める）" }
    }
    */
    private fun placeExpansionPlots(city: CityWorld, count: Int, openingIds: List<Long>, roadEnd: Int): List<Long> {
        if (count == 0) return emptyList()
        val firstX = slotRectX(openingIds.size)
        val base = expansionBaseId(openingIds)
        assertTrue(firstX + 3 * (count - 1) + 2 <= roadEnd, "増設の区画が多すぎます（$count）。敷地が道路の x $roadEnd を超えます")
        return (0 until count).map { i ->
            val id = base + i
            val placed = city.commands.placePlot(PlotId(id), PlotRect(CellPos(firstX + 3 * i, 6), 2, 2))
            assertTrue(placed.ok, "増設の区画 $id を置けません: ${placed.reason}")
            val zoned = city.commands.zonePlot(PlotId(id), ZoneUse.RESIDENTIAL)
            assertTrue(zoned.ok, "増設の区画 $id の用途を決められません: ${zoned.reason}")
            id
        }
    }

    /*
    {
      "責務": { "PeriodRecord": "一期間の終わりの都市の状態（書き出す七つの項目）を表す" },
      "フィールド": {
        "treasury": "資金（残高）",
        "residents": "住民の数",
        "households": "住宅の建物数（稼働中または空室の住宅）",
        "vacancies": "住宅の空室（定員の合計から住民を引いた数、0 未満にしない）",
        "unemployed": "就業者がいない住民の数",
        "jobs": "事業所の雇用の合計",
        "admitted": "その期に受け入れた住民の人数（記録が無い期は 0）",
        "expansions": "その期に増設に成功した建物の数（CITY_EXPANSION が 1 以上の時だけ書き出す）"
      },
      "副作用": {},
      "補足": ["書き出す順は JSON のキーの順と同じ"]
    }
    */
    private final data class PeriodRecord(
        val treasury: Long,
        val residents: Int,
        val households: Int,
        val vacancies: Int,
        val unemployed: Int,
        val jobs: Int,
        val admitted: Int,
        val expansions: Int = 0,
    )

    /*
    {
      "責務": { "playPeriodsRecorded": "期間ごとに止めて、期の終わりの状態を記録しながら、指定の期間の数だけ進める" },
      "処理": [
        "期間ごとに、期の開始時に増設を試す（残りの区画から順に expandBuilding。成功なら次の区画へ、拒否ならその期は終わり）",
        "今の時刻から一期間の長さだけ先まで進める",
        "期の終わりの状態を一組ずつ記録する（その期の増設の成功数を含む）"
      ],
      "引数": {
        "city": "進める都市",
        "jobsPerBuilding": "非住宅の一棟あたりの雇用数（バランスの値）",
        "periodMs": "一期間の長さ（ミリ秒）",
        "periods": "進める期間の数",
        "expansionPlots": "増設に使う住宅の区画の番号（試す順。空なら増設をしない）"
      },
      "戻り値": { "records": "期の終わりごとの状態（順番どおり）" },
      "補足": ["増設を試すのは期の開始時（期の番号は時刻を財政の期間で割った数）なので、expandBuilding の上限の数え直しと一致する"]
    }
    */
    private fun playPeriodsRecorded(
        city: CityWorld,
        jobsPerBuilding: Int,
        periodMs: Long,
        periods: Int,
        expansionPlots: List<Long> = emptyList(),
    ): List<PeriodRecord> {
        val records = mutableListOf<PeriodRecord>()
        var next = 0
        repeat(periods) {
            val expansions = tryExpansions(city, expansionPlots, next)
            next += expansions
            city.runner.advanceTo(city.parts.clock.tick + periodMs)
            // 進めた直後に締まった期の番号（時刻から決まる。期の番号は 0 から）
            val settledPeriod = city.parts.clock.tick / periodMs - 1
            val admitted = city.runner.admittedByPeriod()[settledPeriod] ?: 0
            records += recordPeriod(city, jobsPerBuilding, admitted, expansions)
        }
        return records
    }

    /*
    {
      "責務": { "tryExpansions": "期の開始時に、残りの増設の区画から順に expandBuilding で建てる。拒否されたら、その期はそこで終わる" },
      "処理": [
        "区画を先頭（from の位置）から一つずつ見る",
        "住宅の用途で、定員は city.housingCapacity で expandBuilding を呼ぶ（建設時間 5000 ミリ秒）",
        "成功なら成功数を 1 増やし、次の区画へ。拒否なら止めて、その期の成功数を返す",
        "残りの区画が無ければ止める"
      ],
      "引数": {
        "city": "操作の対象の都市",
        "plots": "増設に使う区画の番号（試す順）",
        "from": "試し始める位置（前の期までに使った数）"
      },
      "戻り値": { "succeeded": "この期に増設に成功した数" },
      "副作用": { "city": "成功した区画に建設を始める（expandBuilding に従う）" },
      "補足": ["拒否の理由は問わない（上限に達した、資金が足りない、など）。拒否された期は何もしない"]
    }
    */
    private fun tryExpansions(city: CityWorld, plots: List<Long>, from: Int): Int {
        var succeeded = 0
        var index = from
        while (index < plots.size) {
            val id = plots[index]
            val result = city.commands.expandBuilding(BuildingId(id), PlotId(id), ZoneUse.RESIDENTIAL, 5_000L, city.housingCapacity)
            if (!result.ok) break
            succeeded += 1
            index += 1
        }
        return succeeded
    }

    /*
    {
      "責務": { "recordPeriod": "今の都市の状態を、書き出す七つの項目として読む（問い合わせだけを行う）" },
      "処理": [
        "住宅の建物を集め、住民の数と稼働中または空室の住宅の数を数える",
        "DemandReport で空室と雇用の合計を求める（空室は 0 未満にしない）",
        "住宅の住民のうち、勤務先（EmploymentRegistry.workplaceOf）が無い人を失業として数える",
        "資金を Treasury.balance で読む",
        "受け入れた人数を引数のまま記録に入れる"
      ],
      "引数": {
        "city": "読む都市",
        "jobsPerBuilding": "非住宅の一棟あたりの雇用数（DemandReport に渡す）",
        "admitted": "その期に受け入れた住民の人数（WorldStepRunner.admittedByPeriod から読んだ値）",
        "expansions": "その期に増設に成功した数（playPeriodsRecorded から渡された値）"
      },
      "戻り値": { "record": "一期間の終わりの状態" },
      "副作用": { "なし": "問い合わせだけを行う" },
      "補足": ["失業は取れる（住民ごとに勤務先の有無を見る）ため 0 にはしない"]
    }
    */
    private fun recordPeriod(city: CityWorld, jobsPerBuilding: Int, admitted: Int, expansions: Int): PeriodRecord {
        val residential = city.parts.lifecycle.exportBuildings().filter { it.use == ZoneUse.RESIDENTIAL }
        val residents = residential.sumOf { it.residents.size }
        val households = residential.count { it.state == BuildingState.OPERATING || it.state == BuildingState.VACANT }
        val demand = DemandReport(city.parts.lifecycle, jobsPerBuilding)
        val unemployed = residential.flatMap { it.residents }.count { city.employment.workplaceOf(it) == null }
        return PeriodRecord(
            treasury = city.parts.treasury.balance(),
            residents = residents,
            households = households,
            vacancies = demand.housingVacancy().coerceAtLeast(0),
            unemployed = unemployed,
            jobs = demand.jobs(),
            admitted = admitted,
            expansions = expansions,
        )
    }

    /*
    {
      "責務": { "toJson": "期の記録を、sample_playthrough.json と同じ形の JSON の文字列にする" },
      "処理": [
        "periods の配列に、期ごとに七つのキーを、この順で書く（admitted は末尾）",
        "withExpansions が真なら、admitted の後に expansions を書く（偽なら今と同じ形）",
        "全体を { \"periods\": [...] } で包む"
      ],
      "引数": {
        "records": "期の終わりごとの記録",
        "withExpansions": "増設の数を書くか（CITY_EXPANSION が 1 以上の時だけ真）"
      },
      "戻り値": { "json": "標準の JSON の文字列（末尾に改行）" },
      "補足": ["値は数値だけなので、文字の型の扱いは要らない", "既定（増設なし）の出力は、withExpansions を偽にして今と同じ形にする"]
    }
    */
    private fun toJson(records: List<PeriodRecord>, withExpansions: Boolean = false): String {
        val body = records.joinToString(",\n") { r ->
            "    {\"treasury\": ${r.treasury}, \"residents\": ${r.residents}, \"households\": ${r.households}, " +
                "\"vacancies\": ${r.vacancies}, \"unemployed\": ${r.unemployed}, \"jobs\": ${r.jobs}, \"admitted\": ${r.admitted}" +
                (if (withExpansions) ", \"expansions\": ${r.expansions}" else "") + "}"
        }
        return "{\n  \"periods\": [\n$body\n  ]\n}\n"
    }

    /*
    {
      "責務": { "playthroughRecordIsWrittenWithFundsAndResidents": "標準の開始手順で 30 期進め、期ごとの状態を JSON に書き出し、資金と住民の数が入っていることを確かめる" },
      "処理": [
        "既定の設定の値で都市を作り、開始の操作を行う",
        "30 期進め、期ごとの状態を記録する",
        "期が 4 以上あることを確かめる",
        "JSON を書き出す。書き出し先は環境変数 CITY_PLAYTHROUGH_OUT があればそのパス、無ければ ../tools/gameplay/out/playthrough.json（フォルダは無ければ作る）",
        "書き出した文字の中に、期の数だけ treasury と residents のキーがあることを確かめる"
      ],
      "エラー": {
        "AssertionError": "期が 4 未満、または書き出した JSON に treasury か residents の欠けがある（理由を含める）"
      }
    }
    */
    @Test
    fun playthroughRecordIsWrittenWithFundsAndResidents() {
        val balance = defaultBalance()
        val city = balance.newWorld(SimulationClock())
        val openingIds = buildOpening(city)
        val expansion = expansionCount()
        val expansionPlots = placeExpansionPlots(city, expansion, openingIds, roadEndX(openingIds.size, expansion))
        val records = playPeriodsRecorded(city, balance.jobsPerBuilding, balance.fiscalPeriodMs, periods = 30, expansionPlots = expansionPlots)
        assertTrue(records.size >= 4, "期が 4 未満です: ${records.size}")

        val outPath = System.getenv("CITY_PLAYTHROUGH_OUT")?.takeIf { it.isNotBlank() } ?: "../tools/gameplay/out/playthrough.json"
        val out = File(outPath)
        out.absoluteFile.parentFile.mkdirs()
        out.writeText(toJson(records, withExpansions = expansion > 0), Charsets.UTF_8)

        val written = out.readText(Charsets.UTF_8)
        val treasuryKeys = Regex("\"treasury\":").findAll(written).count()
        val residentKeys = Regex("\"residents\":").findAll(written).count()
        assertTrue(treasuryKeys == records.size, "資金のキーが期の数と一致しません: $treasuryKeys / ${records.size}")
        assertTrue(residentKeys == records.size, "住民の数のキーが期の数と一致しません: $residentKeys / ${records.size}")
    }

    /*
    {
      "責務": { "playthroughRecordsResidentsAndVacanciesForCapacities4And6": "住宅の定員を 4 と 6 にした二通りで、同じ期間の数だけ遊びを進め、期ごとの住民と空室を記録する" },
      "処理": [
        "例の設定の定員の行（city.housing.capacity=4）を、定員 4 と 6 のそれぞれに置き換えた設定の値を作る",
        "定員ごとに都市を作り、標準の開始手順を行って 30 期進め、期ごとの状態を記録する",
        "定員ごとに、都市の定員が設定の値と同じことを確かめる",
        "定員ごとに、期の数が 30 であること、住民が定員の合計を超えないこと、空室が 0 未満でないことを確かめる",
        "定員ごとの記録を ../tools/gameplay/out/playthrough_capacity<定員>.json に書き出す（フォルダは無ければ作る）"
      ],
      "補足": [
        "二通りとも同じ期間（一期間の長さ、期の数 30）で進めるため、遊びの時間は同じ",
        "既定の設定（定員 4）の開始手順と同じ建物の配置で、定員だけを変える"
      ],
      "エラー": {
        "AssertionError": "定員の不一致、期の数が 30 でない、住民が定員の合計を超える、空室が 0 未満のいずれか（定員と期を含める）"
      }
    }
    */
    @Test
    fun playthroughRecordsResidentsAndVacanciesForCapacities4And6() {
        val text = File("../config/city-builder.balance.example").readText(Charsets.UTF_8)
        for (capacity in listOf(4, 6)) {
            val balance = CityBalanceReader.parse(text.replace("city.housing.capacity=4", "city.housing.capacity=$capacity"))
            val city = balance.newWorld(SimulationClock())
            assertEquals(capacity, city.housingCapacity, "都市の定員が設定の値と一致しません")
            buildOpening(city)
            val records = playPeriodsRecorded(city, balance.jobsPerBuilding, balance.fiscalPeriodMs, periods = 30)
            assertEquals(30, records.size, "定員 $capacity の期の数が 30 ではありません")
            records.forEachIndexed { index, r ->
                assertTrue(r.residents <= r.households * capacity, "定員 $capacity の期 ${index + 1} で住民が定員の合計を超えました: ${r.residents} / ${r.households * capacity}")
                assertTrue(r.vacancies >= 0, "定員 $capacity の期 ${index + 1} で空室が 0 未満です: ${r.vacancies}")
            }
            val out = File("../tools/gameplay/out/playthrough_capacity$capacity.json")
            out.parentFile.mkdirs()
            out.writeText(toJson(records), Charsets.UTF_8)
        }
    }

    /*
    {
      "責務": { "expansionPlotsFitInsideRoadWhenOpeningIsLargeAndExpansionIsTwo": "開始手順が住宅 4・商業 2 で増設が 2 の時、増設の区画が道路の終点 x の内側に収まり、検査が通ることを確かめる" },
      "処理": [
        "例の設定の開始資金を 10000 に置き換えた設定で都市を作る（建設費 500 の六棟ぶんが足りるように）",
        "住宅 4・商業 2・増設 2 として開始手順を行う（道路の終点は roadEndX で延ばす）",
        "道路の終点 x を roadEndX で求め、増設の区画を 2 つ置く（置けなければ試験が失敗する）",
        "増設の最後の区画の右の端（slotRectX(開始手順の数) + 3 + 2）が道路の終点 x 以下であることを確かめる",
        "置いた区画の数が 2 であることを確かめる"
      ],
      "副作用": { "city": "都市の状態を変える（この試験の中だけ）" },
      "エラー": {
        "AssertionError": "増設の区画が置けない、道路の終点 x の外に出る、または置いた数が 2 でない（理由を含める）"
      },
      "補足": ["既定の 20 のままでは住宅 4・商業 2 の増設の区画が x 21 から始まり、道路の外に出る（この試験で延ばす理由）"]
    }
    */
    @Test
    fun expansionPlotsFitInsideRoadWhenOpeningIsLargeAndExpansionIsTwo() {
        // 開始資金は既定の 1500 では六棟に足りないので、この試験だけ 10000 にする（他の設定の値は同じ）
        val text = File("../config/city-builder.balance.example").readText(Charsets.UTF_8)
            .replace("city.treasury.start=1500", "city.treasury.start=10000")
        val balance = CityBalanceReader.parse(text)
        val city = balance.newWorld(SimulationClock())
        val openingIds = buildOpening(city, residential = 4, commercial = 2, expansion = 2)
        val roadEnd = roadEndX(openingIds.size, 2)
        val plots = placeExpansionPlots(city, 2, openingIds, roadEnd)
        val lastRight = slotRectX(openingIds.size) + 3 + 2
        assertTrue(lastRight <= roadEnd, "増設の区画が道路の外に出ます（終点 x $roadEnd・右の端 $lastRight）")
        assertEquals(2, plots.size, "置いた増設の区画の数が 2 ではありません")
    }

    /*
    {
      "責務": { "expansionIdsAndRectsDoNotOverlapOpeningWhenOpeningGrows": "開始手順の建物の数を増やしても、増設の番号と置き場所が開始手順と重ならないことを確かめる（都市は作らず、番号と位置の決め方の関数を直接試す）" },
      "処理": [
        "住宅の数を 0 から 40、商業の数を 0 から 5 まで組み合わせる",
        "開始手順の番号の集まりと、増設の番号の始まりを求める",
        "開始手順の番号がすべて増設の番号の始まりより小さいことを確かめる（番号が重ならない）",
        "開始手順の最後の敷地の右の端（x + 2）が、増設の最初の敷地の左の端より手前にあることを確かめる（置き場所が重ならない）"
      ],
      "エラー": {
        "AssertionError": "開始手順と増設の番号が重なる、または置き場所が重なる（住宅と商業の数を含める）"
      },
      "補足": ["住宅の数 40 は、番号が 40 を超える場合を含むために試す（開始手順の番号は最大で 47 になる）"]
    }
    */
    @Test
    fun expansionIdsAndRectsDoNotOverlapOpeningWhenOpeningGrows() {
        for (residential in 0..40) {
            for (commercial in 0..5) {
                assertNoExpansionOverlap(residential, commercial)
            }
        }
    }

    /*
    {
      "責務": { "assertNoExpansionOverlap": "指定した住宅と商業の棟数について、開始手順と増設の番号および置き場所が重ならないことを確かめる" },
      "引数": {
        "residential": "開始手順の住宅の棟数",
        "commercial": "開始手順の商業の棟数"
      },
      "エラー": {
        "AssertionError": "番号または置き場所が重なった場合"
      }
    }
    */
    private fun assertNoExpansionOverlap(residential: Int, commercial: Int) {
        val ids = openingPlotIds(residential, commercial)
        val base = expansionBaseId(ids)
        assertTrue(ids.all { it < base }, "増設の番号 $base が開始手順の番号と重なります（住宅 $residential・商業 $commercial）")
        val slots = ids.size
        if (slots == 0) return
        val lastRight = slotRectX(slots - 1) + 2
        assertTrue(lastRight <= slotRectX(slots), "増設の置き場所が開始手順と重なります（住宅 $residential・商業 $commercial）")
    }
}
