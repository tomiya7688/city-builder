package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.WorldSnapshot

/*
{
  "責務": { "CityWorld": "都市の部品を一つの組として作り、教育・在庫・経済・財政・操作を同じ部品に接続する（構成の根）" },
  "フィールド": {
    "parts": "都市の部品（時刻・道路・建物・住民など）",
    "education": "在学の台帳（学校の枠を稼働中の定員に同期する）",
    "inventory": "在庫の台帳（製造と補充が使う）",
    "runner": "時刻を進める役（財政・経済・在学の同期を含む）",
    "commands": "UIからの操作（撤去の在学の検査を含む）",
    "housingCapacity": "住宅一棟あたりの既定の住民の定員（設定 city.housing.capacity から渡される。読み取り専用）"
  },
  "処理": [
    "部品を空の都市として作り、在学と在庫を空で用意する",
    "製造・購買・経済・財政を、同じ在庫と建物の状態に結ぶ",
    "時刻を進める役と操作を、同じ在学と部品に結ぶ"
  ],
  "副作用": {},
  "補足": [
    "各部品の状態は各部品が守る。この型は組み合わせだけを持つ",
    "保存からの復元は後続（在学の枠は今の稼働中の定員から同期し直す）",
    "バランスの値（期間・枠・税・建設費）は呼び出し側が渡す。既定値を持たない"
  ]
}
*/
final class CityWorld(
    val parts: WorldParts,
    val education: EducationLedger,
    val inventory: InventoryLedger,
    val runner: WorldStepRunner,
    val commands: CityCommands,
    // 非住宅の勤務先の登録（住民の勤務先を保つ）
    val employment: EmploymentRegistry,
    // 住宅一棟あたりの既定の住民の定員（読み取り専用。設定の city.housing.capacity から渡される）
    val housingCapacity: Int = CityBalanceReader.DEFAULT_HOUSING_CAPACITY,
    // 電力・上水・下水の独立接続網
    val utilities: CityUtilities = CityUtilities(),
    // 医療・警察・消防・ごみ収集の公共サービス基盤
    val services: CityServices = CityServices(),
    // 公共交通の路線・停留所・乗降
    val transit: TransitNetwork = TransitNetwork(),
    // 汚染・満足度・地価
    val environment: CityEnvironment = CityEnvironment(),
    // 地区と地区政策
    val districts: DistrictRegistry = DistrictRegistry(),
    // 季節と天候
    val climate: CityClimate = CityClimate(),
    // 進行中の災害と履歴
    val disasters: DisasterTracker = DisasterTracker(),
    // 敷地ごとの自然資源
    val resources: CityResources = CityResources(),
    // 域外貿易・来訪者の記録
    val externalPort: ExternalPortLedger = ExternalPortLedger(),
) {
    companion object {
        /*
        {
          "責務": { "create": "空の都市を、バランスの値と時計・地形から組み立てる" },
          "処理": [
            "空の部品を地形と時計から作る",
            "在学と在庫を空で作る",
            "製造・購買・経済・財政を作り、時刻を進める役に渡す",
            "操作に部品と在学を渡す"
          ],
          "引数": {
            "clock": "時計",
            "terrain": "地形",
            "recipes": "製造の式",
            "productionSlotUnits": "工場一棟の生産の枠",
            "purchaseQuantities": "商品ごとの一人あたりの購買の量",
            "storeSlotUnits": "店舗一軒の在庫の枠",
            "economyPeriodMs": "経済の期間の長さ",
            "fiscalPeriodMs": "財政の期間の長さ",
            "taxPerResident": "住民一人あたりの税",
            "businessTaxPerBuilding": "事業所一棟あたりの事業税",
            "upkeepPerBuilding": "稼働中の建物一棟あたりの維持費（期間ごと）",
            "buildCost": "建設費",
            "notificationCapacity": "出来事の記録の上限",
            "housingCapacity": "住宅一棟あたりの既定の住民の定員（省略時は CityBalanceReader.DEFAULT_HOUSING_CAPACITY）",
            "expansionPerPeriod": "一期間に増設できる建物の数の上限（1 以上。省略時は CityBalanceReader.DEFAULT_EXPANSION_PER_PERIOD）"
          },
          "戻り値": { "city": "組み立てた都市" },
          "エラー": { "IllegalArgumentException": "各部品の検査（期間・枠・税・建設費）のいずれかに失敗する" }
        }
        */
        fun create(
            clock: SimulationClock,
            terrain: TerrainGrid,
            recipes: List<ProductionRecipe>,
            productionSlotUnits: Long,
            purchaseQuantities: PurchaseQuantities,
            storeSlotUnits: Long,
            economyPeriodMs: Long,
            fiscalPeriodMs: Long,
            taxPerResident: Long,
            businessTaxPerBuilding: Long,
            upkeepPerBuilding: Long = 0L,
            buildCost: Long,
            notificationCapacity: Int,
            startingFunds: Long = 0L,
            population: PopulationRules = PopulationRules(),
            housingCapacity: Int = CityBalanceReader.DEFAULT_HOUSING_CAPACITY,
            expansionPerPeriod: Int = CityBalanceReader.DEFAULT_EXPANSION_PER_PERIOD,
            utilities: CityUtilities = CityUtilities(),
            services: CityServices = CityServices(),
            transit: TransitNetwork = TransitNetwork(),
            districts: DistrictRegistry = DistrictRegistry(),
            climate: CityClimate = CityClimate(),
            disasters: DisasterTracker = DisasterTracker(),
            resources: CityResources = CityResources(),
            externalPort: ExternalPortLedger = ExternalPortLedger(),
        ): CityWorld {
            val parts = WorldParts.empty(clock, GroupRegistry(), EventQueue(), terrain, treasury = Treasury(startingFunds))
            return assemble(
                parts, EducationLedger(schoolSeats = 0L), InventoryLedger(),
                EmploymentRegistry(parts.lifecycle, population.jobsPerBuilding),
                recipes, productionSlotUnits, purchaseQuantities, storeSlotUnits,
                economyPeriodMs, fiscalPeriodMs, taxPerResident, businessTaxPerBuilding, upkeepPerBuilding,
                buildCost, notificationCapacity, population, housingCapacity, expansionPerPeriod,
            )
        }

        /*
        {
          "責務": { "restore": "保存の状態から都市を組み立て直し、在学の枠を稼働中の定員から同期する" },
          "処理": [
            "保存から部品を復元する（検査は部品の復元が行う）",
            "在学の枠を、復元した稼働中の学校の定員の合計にして在学を戻す",
            "在庫を保存から戻す",
            "残りの組み立ては create と同じ（同じバランスの値を使う）"
          ],
          "引数": {
            "snapshot": "保存された都市の状態",
            "graph": "保存に対応する交通の網",
            "recipes": "製造の式（バランスの値）",
            "productionSlotUnits": "工場一棟の生産の枠",
            "purchaseQuantities": "商品ごとの一人あたりの購買の量",
            "storeSlotUnits": "店舗一軒の在庫の枠",
            "economyPeriodMs": "経済の期間の長さ",
            "fiscalPeriodMs": "財政の期間の長さ",
            "taxPerResident": "住民一人あたりの税",
            "businessTaxPerBuilding": "事業所一棟あたりの事業税",
            "upkeepPerBuilding": "稼働中の建物一棟あたりの維持費（期間ごと）",
            "buildCost": "建設費",
            "notificationCapacity": "出来事の記録の上限",
            "housingCapacity": "住宅一棟あたりの既定の住民の定員（省略時は CityBalanceReader.DEFAULT_HOUSING_CAPACITY。設定の値を渡す）",
            "expansionPerPeriod": "一期間に増設できる建物の数の上限（1 以上。省略時は CityBalanceReader.DEFAULT_EXPANSION_PER_PERIOD）"
          },
          "戻り値": { "city": "復元した都市" },
          "エラー": { "IllegalArgumentException": "保存値の整合、在学の枠を超える在学、在庫の重複のいずれか" },
          "補足": ["在学の枠は保存された値ではなく、復元した稼働中の学校から決める（同期し直す）"]
        }
        */
        fun restore(
            snapshot: WorldSnapshot,
            graph: TrafficGraph,
            recipes: List<ProductionRecipe>,
            productionSlotUnits: Long,
            purchaseQuantities: PurchaseQuantities,
            storeSlotUnits: Long,
            economyPeriodMs: Long,
            fiscalPeriodMs: Long,
            taxPerResident: Long,
            businessTaxPerBuilding: Long,
            upkeepPerBuilding: Long = 0L,
            buildCost: Long,
            notificationCapacity: Int,
            population: PopulationRules,
            housingCapacity: Int = CityBalanceReader.DEFAULT_HOUSING_CAPACITY,
            expansionPerPeriod: Int = CityBalanceReader.DEFAULT_EXPANSION_PER_PERIOD,
            utilities: CityUtilities = CityUtilities(),
            services: CityServices = CityServices(),
            transit: TransitNetwork = TransitNetwork(),
            districts: DistrictRegistry = DistrictRegistry(),
            climate: CityClimate = CityClimate(),
            disasters: DisasterTracker = DisasterTracker(),
            resources: CityResources = CityResources(),
            externalPort: ExternalPortLedger = ExternalPortLedger(),
        ): CityWorld {
            val snapshotter = WorldSnapshotter()
            val parts = snapshotter.restore(snapshot, graph)
            val education = snapshotter.restoreEducation(snapshot, SchoolSeats(parts.lifecycle).count())
            val inventory = snapshotter.restoreInventory(snapshot)
            val employment = snapshotter.restoreEmployment(snapshot, parts, population.jobsPerBuilding)
            val utilities = snapshotter.restoreUtilities(snapshot)
            val services = snapshotter.restoreServices(snapshot)
            val climate = snapshotter.restoreClimate(snapshot)
            val resources = snapshotter.restoreResources(snapshot)
            val externalPort = snapshotter.restoreExternalPort(snapshot)
            val districts = snapshotter.restoreDistricts(snapshot)
            val disasters = snapshotter.restoreDisasters(snapshot)
            val transit = snapshotter.restoreTransit(snapshot)
            val world = assemble(
                parts, education, inventory, employment,
                recipes, productionSlotUnits, purchaseQuantities, storeSlotUnits,
                economyPeriodMs, fiscalPeriodMs, taxPerResident, businessTaxPerBuilding, upkeepPerBuilding,
                buildCost, notificationCapacity, population, housingCapacity, expansionPerPeriod,
                utilities, services, transit, districts, climate, disasters, resources, externalPort,
            )
            world.commands.restoreExpansion(snapshot.expansionPeriod, snapshot.expansionsThisPeriod)
            return world
        }

        /*
        {
          "責務": { "assemble": "部品・在学・在庫を、製造・購買・経済・財政・時刻の役・操作に結んで都市を作る（create と restore の共通部分）" },
          "処理": [
            "製造・購買・経済・財政を、同じ在庫と建物の状態に結ぶ",
            "時刻を進める役と操作を、同じ在学と部品に結ぶ",
            "住民の入居を、都市の世帯登録（parts.households）に結ぶ（入居した住民が世帯として数えられるように）"
          ],
          "引数": {
            "parts": "都市の部品",
            "education": "在学の台帳",
            "inventory": "在庫の台帳",
            "recipes": "製造の式",
            "productionSlotUnits": "工場一棟の生産の枠",
            "purchaseQuantities": "商品ごとの一人あたりの購買の量",
            "storeSlotUnits": "店舗一軒の在庫の枠",
            "economyPeriodMs": "経済の期間の長さ",
            "fiscalPeriodMs": "財政の期間の長さ",
            "taxPerResident": "住民一人あたりの税",
            "businessTaxPerBuilding": "事業所一棟あたりの事業税",
            "upkeepPerBuilding": "稼働中の建物一棟あたりの維持費（期間ごと）",
            "buildCost": "建設費",
            "notificationCapacity": "出来事の記録の上限",
            "housingCapacity": "住宅一棟あたりの既定の住民の定員（省略時は CityBalanceReader.DEFAULT_HOUSING_CAPACITY）",
            "expansionPerPeriod": "一期間に増設できる建物の数の上限（1 以上。省略時は CityBalanceReader.DEFAULT_EXPANSION_PER_PERIOD）"
          },
          "戻り値": { "city": "組み立てた都市" },
          "エラー": { "IllegalArgumentException": "各部品の検査（期間・枠・税・建設費）のいずれかに失敗する" }
        }
        */
        private fun assemble(
            parts: WorldParts,
            education: EducationLedger,
            inventory: InventoryLedger,
            employment: EmploymentRegistry,
            recipes: List<ProductionRecipe>,
            productionSlotUnits: Long,
            purchaseQuantities: PurchaseQuantities,
            storeSlotUnits: Long,
            economyPeriodMs: Long,
            fiscalPeriodMs: Long,
            taxPerResident: Long,
            businessTaxPerBuilding: Long,
            upkeepPerBuilding: Long = 0L,
            buildCost: Long,
            notificationCapacity: Int,
            population: PopulationRules,
            housingCapacity: Int = CityBalanceReader.DEFAULT_HOUSING_CAPACITY,
            expansionPerPeriod: Int = CityBalanceReader.DEFAULT_EXPANSION_PER_PERIOD,
            utilities: CityUtilities = CityUtilities(),
            services: CityServices = CityServices(),
            transit: TransitNetwork = TransitNetwork(),
            districts: DistrictRegistry = DistrictRegistry(),
            climate: CityClimate = CityClimate(),
            disasters: DisasterTracker = DisasterTracker(),
            resources: CityResources = CityResources(),
            externalPort: ExternalPortLedger = ExternalPortLedger(),
        ): CityWorld {
            val manufacturing = Manufacturing(parts.lifecycle, inventory, recipes, productionSlotUnits)
            val purchases = PurchasePlan(parts.lifecycle, inventory, storeSlotUnits, purchaseQuantities)
            val economy = EconomyPulse(parts.lifecycle, inventory, manufacturing, purchases, storeSlotUnits, economyPeriodMs)
            val fiscal = FiscalPeriod(parts.lifecycle, parts.treasury, taxPerResident, businessTaxPerBuilding, upkeepPerBuilding)
            val runner = WorldStepRunner(
                parts,
                NotificationLog(notificationCapacity),
                fiscal,
                fiscalPeriodMs,
                economy,
                education,
                ResidentArrivals(PopulationGrowth(parts.lifecycle, employment, parts.households), parts.lifecycle, population.jobsPerBuilding, population.arrivalsPerThousandPeriods),
            )
            val commands = CityCommands(parts, parts.treasury, buildCost, education, expansionPerPeriod, fiscalPeriodMs)
            return CityWorld(
                parts, education, inventory, runner, commands, employment, housingCapacity,
                utilities, services, transit, CityEnvironment(), districts, climate, disasters, resources, externalPort,
            )
        }
    }
}
