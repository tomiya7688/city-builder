package com.tomiya.citybuilder.process

/*
{
  "責務": { "FiscalPeriod": "一期間の税収（住民税と事業税）を、住民と稼働中の建物から求めて資金に反映する" },
  "フィールド": {
    "lifecycle": "建物の状態（参照のみ）",
    "treasury": "都市の資金（更新する）",
    "taxPerResident": "稼働中の住宅の住民一人あたりの税収（バランスデータから渡す）",
    "businessTaxPerBuilding": "稼働中の非住宅の建物一棟あたりの事業税（バランスデータから渡す）"
  },
  "処理": [
    "稼働中の住宅の住民の数から住民税を求めて資金に加える",
    "稼働中の商業・工業・オフィスの棟数から事業税を求めて資金に加える"
  ],
  "副作用": { "treasury": "税収を加える" },
  "エラー": { "IllegalArgumentException": "税率が負" },
  "補足": [
    "維持費は公共施設（電力・浄水・医療など、後続）の運営費・維持費として扱う。私有の建物には課さない（POPULATION_ECONOMY §税と支出）",
    "期間の長さは時刻の進行が決める（WorldStepRunner）"
  ]
}
*/
final class FiscalPeriod(
    private val lifecycle: BuildingLifecycle,
    private val treasury: Treasury,
    private val taxPerResident: Long,
    private val businessTaxPerBuilding: Long,
    private val upkeepPerBuilding: Long = 0L,
) {
    init {
        // 税率は負にならない
        require(taxPerResident >= 0 && businessTaxPerBuilding >= 0 && upkeepPerBuilding >= 0) { "税率と維持費は 0 以上である必要があります" }
    }

    /*
    {
      "責務": { "apply": "連続する期間の税収を、期間の数だけまとめて資金に反映する" },
      "処理": [
        "稼働中の住宅の住民の数と非住宅の棟数を一度だけ数える",
        "一期間の税収を求め、期間の数を掛けて資金に加える",
        "稼働中の建物の棟数に維持費を掛けた額を、残高の範囲で期間の数だけ引く"
      ],
      "引数": { "periods": "締める期間の数（0以上）。その間は建物の状態が変わらないこと" },
      "副作用": { "treasury": "税収を加える" },
      "エラー": { "IllegalArgumentException": "期間の数が負" }
    }
    */
    fun apply(periods: Long) {
        require(periods >= 0) { "期間の数は 0 以上である必要があります: $periods" }
        if (periods == 0L) return
        val buildings = lifecycle.exportBuildings()
        val operating = buildings.filter { it.state == BuildingState.OPERATING }
        val residents = operating.filter { it.use == ZoneUse.RESIDENTIAL }.sumOf { it.residents.size }.toLong()
        val businesses = operating.count { it.use.employsWorkers }.toLong()
        treasury.earn(periods * (residents * taxPerResident + businesses * businessTaxPerBuilding))
        treasury.charge(periods * operating.size.toLong() * upkeepPerBuilding)
    }
}
