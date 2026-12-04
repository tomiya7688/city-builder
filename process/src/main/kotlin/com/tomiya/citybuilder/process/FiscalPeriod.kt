package com.tomiya.citybuilder.process

/*
{
  "責務": { "FiscalPeriod": "一期間の税収と維持費を、住民と稼働中の建物から求めて資金に反映する" },
  "フィールド": {
    "lifecycle": "建物の状態（参照のみ）",
    "treasury": "都市の資金（更新する）",
    "taxPerResident": "住民一人あたりの税収（バランスデータから渡す）",
    "upkeepPerBuilding": "稼働中の建物一棟あたりの維持費（バランスデータから渡す）"
  },
  "処理": [
    "住民の数から税収を求めて資金に加える",
    "稼働中の建物の数から維持費を求める",
    "資金の範囲で維持費を支払い、足りない分は未払いとして返す（負債は作らない）"
  ],
  "副作用": { "treasury": "税収を加え、維持費を支払う" },
  "エラー": { "IllegalArgumentException": "税率・維持費が負" },
  "補足": ["期間の長さと、いつ呼ぶかは呼び出し側（時刻の進行）が決める", "税と維持費の数値はバランスデータ（既定値なし）"]
}
*/
final class FiscalPeriod(
    private val lifecycle: BuildingLifecycle,
    private val treasury: Treasury,
    private val taxPerResident: Long,
    private val upkeepPerBuilding: Long,
) {
    init {
        // 税率と維持費は負にならない
        require(taxPerResident >= 0 && upkeepPerBuilding >= 0) { "税率と維持費は 0 以上である必要があります" }
    }

    /*
    {
      "責務": { "apply": "一期間の税収と維持費を資金に反映し、未払いを返す" },
      "処理": [
        "住民の数に税率を掛けた税収を資金に加える",
        "稼働中の建物の数に維持費を掛けた額を求める",
        "資金で払える分だけ支払い、残りを未払いとする"
      ],
      "戻り値": { "unpaid": "払えなかった維持費（0なら全額払えた）" },
      "副作用": { "treasury": "税収を加え、維持費を支払う" }
    }
    */
    fun apply(): Long {
        val buildings = lifecycle.exportBuildings()
        // 税の基礎は稼働中の住宅の住民だけ（空室・建設中の建物には住民がいない）
        val residents = buildings.filter { it.state == BuildingState.OPERATING && it.use == ZoneUse.RESIDENTIAL }
            .sumOf { it.residents.size }.toLong()
        treasury.earn(residents * taxPerResident)
        val due = buildings.count { it.state == BuildingState.OPERATING } * upkeepPerBuilding
        val paid = minOf(due, treasury.balance())
        treasury.spend(paid)
        return due - paid
    }
}
