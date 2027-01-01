package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.WorldSnapshot
/*
{
  "責務": { "CityBalance": "都市を組み立てるための、バランスの値の全体（経済・地形・財政・建設・記録）を持つ" },
  "フィールド": {
    "economy": "経済のバランス（期間・枠・購買・製造の式）",
    "terrainWidth": "地形の幅（セル）",
    "terrainHeight": "地形の高さ（セル）",
    "fiscalPeriodMs": "財政の期間の長さ（ミリ秒）",
    "taxPerResident": "住民一人あたりの税",
    "businessTaxPerBuilding": "事業所一棟あたりの事業税",
    "upkeepPerBuilding": "稼働中の建物一棟あたりの維持費（期間ごと）",
    "buildCost": "建設費",
    "notificationCapacity": "出来事の記録の上限",
    "housingCapacity": "住宅一棟あたりの住民の定員（1 以上）",
    "expansionPerPeriod": "一期間に増設できる建物の数の上限（1 以上。キーは city.expansion.perPeriod）"
  },
  "処理": ["値の範囲を検査する", "都市を組み立てる（CityWorld.create と同じ値を使う）"],
  "補足": [
    "コードに既定値は持たない。値はファイル（city-builder.balance）から読む（ADR-035・ADR-040）",
    "期間・税・建設費・記録は、ここでの検査で不正な値を起動前に拒否する"
  ]
}
*/
final data class CityBalance(
    val economy: EconomyBalance,
    val terrainWidth: Int,
    val terrainHeight: Int,
    val fiscalPeriodMs: Long,
    val taxPerResident: Long,
    val businessTaxPerBuilding: Long,
    val upkeepPerBuilding: Long = CityBalanceReader.DEFAULT_UPKEEP_PER_BUILDING,
    val buildCost: Long,
    val notificationCapacity: Int,
    val startingFunds: Long,
    // 非住宅の建物一棟あたりの雇用数（需要の表示に使う。仮の値）
    val jobsPerBuilding: Int = CityBalanceReader.DEFAULT_JOBS_PER_BUILDING,
    // 一期間に来る住民の数（仮の値。0 なら受け入れない）
    val arrivalsPerPeriod: Int = CityBalanceReader.DEFAULT_ARRIVALS_PER_PERIOD,
    val arrivalsPerThousandPeriods: Int = arrivalsPerPeriod * 1_000,
    // 住宅一棟あたりの住民の定員（設定値。1 以上。既定は CityBalanceReader の値）
    val housingCapacity: Int = CityBalanceReader.DEFAULT_HOUSING_CAPACITY,
    // 一期間に増設できる建物の数の上限（1 以上。設定 city.expansion.perPeriod。既定は CityBalanceReader の値）
    val expansionPerPeriod: Int = CityBalanceReader.DEFAULT_EXPANSION_PER_PERIOD,
) {
    init {
        require(terrainWidth in TERRAIN_RANGE && terrainHeight in TERRAIN_RANGE) {
            "地形の幅と高さは ${TERRAIN_RANGE.first} から ${TERRAIN_RANGE.last} の間にしてください: ${terrainWidth}x$terrainHeight"
        }
        require(fiscalPeriodMs >= 1L) { "財政の期間は 1 以上である必要があります: $fiscalPeriodMs" }
        require(taxPerResident >= 0L) { "住民一人あたりの税は 0 以上である必要があります: $taxPerResident" }
        require(businessTaxPerBuilding >= 0L) { "事業税は 0 以上である必要があります: $businessTaxPerBuilding" }
        require(upkeepPerBuilding >= 0L) { "維持費は 0 以上である必要があります: $upkeepPerBuilding" }
        require(buildCost >= 0L) { "建設費は 0 以上である必要があります: $buildCost" }
        require(housingCapacity >= 1) { "住宅の定員は 1 以上である必要があります: $housingCapacity" }
        require(expansionPerPeriod >= 1) { "増設の上限は 1 以上である必要があります: $expansionPerPeriod" }
        require(notificationCapacity in NOTIFICATION_RANGE) {
            "出来事の記録の上限は ${NOTIFICATION_RANGE.first} から ${NOTIFICATION_RANGE.last} の間にしてください: $notificationCapacity"
        }
    }

    /*
    {
      "責務": { "newWorld": "この値で、指定の時計を持つ新しい都市を組み立てる" },
      "引数": { "clock": "都市の時計（画面と操作で同じものを使う）" },
      "戻り値": { "world": "組み立てた都市" },
      "副作用": { "なし": "値は変えない。都市は新しく作る" }
    }
    */
    fun newWorld(clock: SimulationClock): CityWorld = CityWorld.create(
        clock = clock,
        terrain = TerrainGrid(terrainWidth, terrainHeight, emptySet()),
        recipes = economy.recipes,
        productionSlotUnits = economy.productionSlotUnits,
        purchaseQuantities = economy.purchaseQuantities,
        storeSlotUnits = economy.storeSlotUnits,
        economyPeriodMs = economy.periodMs,
        fiscalPeriodMs = fiscalPeriodMs,
        taxPerResident = taxPerResident,
        businessTaxPerBuilding = businessTaxPerBuilding,
        upkeepPerBuilding = upkeepPerBuilding,
        buildCost = buildCost,
        notificationCapacity = notificationCapacity,
        startingFunds = startingFunds,
        population = PopulationRules(jobsPerBuilding = jobsPerBuilding, arrivalsPerPeriod = arrivalsPerPeriod, arrivalsPerThousandPeriods = arrivalsPerThousandPeriods),
        housingCapacity = housingCapacity,
        expansionPerPeriod = expansionPerPeriod,
    )

    /*
    {
      "責務": { "restoreWorld": "この値で、保存の状態から都市を組み立て直す（newWorld と同じ値を使う）" },
      "引数": { "snapshot": "保存された都市の状態", "graph": "保存に対応する交通の網" },
      "戻り値": { "world": "復元した都市（時計は保存の時刻を持つ新しいもの）" },
      "エラー": { "IllegalArgumentException": "保存値の整合が取れない" }
    }
    */
    fun restoreWorld(snapshot: WorldSnapshot, graph: TrafficGraph): CityWorld = CityWorld.restore(
        snapshot = snapshot,
        graph = graph,
        recipes = economy.recipes,
        productionSlotUnits = economy.productionSlotUnits,
        purchaseQuantities = economy.purchaseQuantities,
        storeSlotUnits = economy.storeSlotUnits,
        economyPeriodMs = economy.periodMs,
        fiscalPeriodMs = fiscalPeriodMs,
        taxPerResident = taxPerResident,
        businessTaxPerBuilding = businessTaxPerBuilding,
        upkeepPerBuilding = upkeepPerBuilding,
        buildCost = buildCost,
        notificationCapacity = notificationCapacity,
        population = PopulationRules(jobsPerBuilding = jobsPerBuilding, arrivalsPerPeriod = arrivalsPerPeriod, arrivalsPerThousandPeriods = arrivalsPerThousandPeriods),
        housingCapacity = housingCapacity,
        expansionPerPeriod = expansionPerPeriod,
    )

    private companion object {
        // 地形の一辺の範囲（セル）
        val TERRAIN_RANGE = 8..512

        // 出来事の記録の上限の範囲
        val NOTIFICATION_RANGE = 1..100_000
    }
}
