package com.tomiya.citybuilder.process

/*
{
  "責務": { "CityBalanceReader": "city-builder.balance の文字から CityBalance を読む（city. のキーは都市の値、残りは経済の値）" },
  "処理": [
    "全体を key=value として読み、重複と形の誤りを拒否する",
    "city. で始まるキーを都市の値として読み、必須の欠落・未知のキーを拒否する",
    "残りの行を EconomyBalanceReader へ渡す"
  ],
  "補足": ["キーの名前は docs/OPERATION_ACCESSIBILITY.md の「バランスの設定」に書く"]
}
*/
object CityBalanceReader {
    /*
    {
      "責務": { "parse": "設定の文字列から都市のバランスを読む" },
      "引数": { "text": "city-builder.balance の中身" },
      "戻り値": { "balance": "読んだバランス" },
      "エラー": { "IllegalArgumentException": "形の誤り、必須の欠落、未知のキー、範囲外の値" }
    }
    */
    fun parse(text: String): CityBalance {
        val all = SettingsText.parse(text)
        val city = all.filterKeys { it.startsWith(CITY_PREFIX) }
        val unknown = city.keys - REQUIRED - OPTIONAL
        require(unknown.isEmpty()) { "未知の都市のキーがあります: ${unknown.sorted().joinToString(", ")}" }
        val missing = REQUIRED - city.keys
        require(missing.isEmpty()) { "必須の都市のキーがありません: ${missing.sorted().joinToString(", ")}" }
        val economy = EconomyBalanceReader.parse(economyPart(text))
        return CityBalance(
            economy = economy,
            terrainWidth = int(city, "city.terrain.width"),
            terrainHeight = int(city, "city.terrain.height"),
            fiscalPeriodMs = long(city, "city.fiscal.periodMs"),
            taxPerResident = long(city, "city.tax.perResident"),
            businessTaxPerBuilding = long(city, "city.tax.businessPerBuilding"),
            upkeepPerBuilding = city["city.upkeep.perBuilding"]?.let { long(city, "city.upkeep.perBuilding") } ?: DEFAULT_UPKEEP_PER_BUILDING,
            buildCost = long(city, "city.build.cost"),
            notificationCapacity = int(city, "city.notification.capacity"),
            startingFunds = city["city.treasury.start"]?.let { long(city, "city.treasury.start") } ?: DEFAULT_STARTING_FUNDS,
            jobsPerBuilding = city["city.jobs.perBuilding"]?.let { int(city, "city.jobs.perBuilding") } ?: DEFAULT_JOBS_PER_BUILDING,
            arrivalsPerPeriod = city["city.population.arrivalsPerPeriod"]?.let { int(city, "city.population.arrivalsPerPeriod") } ?: DEFAULT_ARRIVALS_PER_PERIOD,
            // 端数の指定があれば、整数の指定より優先する
            arrivalsPerThousandPeriods = city["city.population.arrivalsPerThousandPeriods"]?.let { int(city, "city.population.arrivalsPerThousandPeriods") }
                ?: ((city["city.population.arrivalsPerPeriod"]?.let { int(city, "city.population.arrivalsPerPeriod") } ?: DEFAULT_ARRIVALS_PER_PERIOD) * 1_000),
            housingCapacity = city["city.housing.capacity"]?.let { int(city, "city.housing.capacity") } ?: DEFAULT_HOUSING_CAPACITY,
            expansionPerPeriod = city["city.expansion.perPeriod"]?.let { int(city, "city.expansion.perPeriod") } ?: DEFAULT_EXPANSION_PER_PERIOD,
        )
    }

    /*
    {
      "責務": { "economyPart": "city. のキーの行を除き、経済の行だけを残す" },
      "引数": { "text": "設定の全体" },
      "戻り値": { "economy": "経済の行の文字" }
    }
    */
    private fun economyPart(text: String): String = text.lines().filter { raw ->
        val line = raw.trim()
        val key = line.substringBefore('=', missingDelimiterValue = "").trim()
        !key.startsWith(CITY_PREFIX)
    }.joinToString("\n")

    /*
    {
      "責務": { "long": "都市のキーの数値を読む（0 以上）" },
      "引数": { "map": "都市のキーの対応", "key": "キー" },
      "戻り値": { "value": "数値" },
      "エラー": { "IllegalArgumentException": "数値でない、負" }
    }
    */
    private fun long(map: Map<String, String>, key: String): Long {
        val value = map.getValue(key).toLongOrNull() ?: throw IllegalArgumentException("数値ではありません: $key=${map[key]}")
        require(value >= 0L) { "値は 0 以上である必要があります: $key=$value" }
        return value
    }

    /*
    {
      "責務": { "int": "都市のキーの整数を読む（long の範囲の検査を受ける）" },
      "引数": { "map": "都市のキーの対応", "key": "キー" },
      "戻り値": { "value": "整数" },
      "エラー": { "IllegalArgumentException": "整数の範囲外、数値でない" }
    }
    */
    private fun int(map: Map<String, String>, key: String): Int {
        val value = long(map, key)
        require(value <= Int.MAX_VALUE) { "値が大きすぎます: $key=$value" }
        return value.toInt()
    }

    private const val CITY_PREFIX = "city."

    // 都市のキーの一覧（これ以外の city. のキーは拒否する）
    private val REQUIRED = setOf(
        "city.terrain.width",
        "city.terrain.height",
        "city.fiscal.periodMs",
        "city.tax.perResident",
        "city.tax.businessPerBuilding",
        "city.build.cost",
        "city.notification.capacity",
    )

    // 省略できる都市のキー。省略時は DEFAULT_STARTING_FUNDS を使い、既存の設定ファイルも起動できるようにする
    private val OPTIONAL = setOf("city.treasury.start", "city.jobs.perBuilding", "city.population.arrivalsPerPeriod", "city.population.arrivalsPerThousandPeriods", "city.upkeep.perBuilding", "city.housing.capacity", "city.expansion.perPeriod")

    // 開始資金の既定値（仮の値。住宅を二棟建てられる額）
    const val DEFAULT_STARTING_FUNDS = 1500L

    // 非住宅の建物一棟あたりの雇用数の既定値（仮の値）
    const val DEFAULT_JOBS_PER_BUILDING = 10

    // 一期間に来る住民の数の既定値（仮の値。住宅と雇用の空きの範囲でだけ入居する）
    const val DEFAULT_ARRIVALS_PER_PERIOD = 2

    // 稼働中の建物一棟あたりの維持費（期間ごと）。省略時は 5 とし、収入と釣り合う範囲で支出を作る
    const val DEFAULT_UPKEEP_PER_BUILDING = 5L

    // 住宅一棟あたりの住民の定員の既定値。既存の処理（住宅の定員 4 の試験と操作の例）が使う値に合わせる
    const val DEFAULT_HOUSING_CAPACITY = 4

    // 一期間に増設できる建物の数の上限の既定値（1 期間に 1 棟まで）
    const val DEFAULT_EXPANSION_PER_PERIOD = 1
}
