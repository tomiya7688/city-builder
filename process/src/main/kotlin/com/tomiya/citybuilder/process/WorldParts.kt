package com.tomiya.citybuilder.process

/*
{
  "責務": { "WorldParts": "都市の正規状態を構成する部品（時計・個体・キュー・配置・建物・予約・経路・容量）をまとめて渡す" },
  "フィールド": {
    "clock": "論理時刻",
    "registry": "個体の正規の移動条件と派生の集団",
    "queue": "イベントキュー（建物の完成予定と到達予約の両方を入れる）",
    "graph": "交通の網（境界の定義）。保存の対象ではなく、復元のときに渡す",
    "layout": "道路と敷地",
    "zoning": "敷地の用途",
    "lifecycle": "建物の状態",
    "scheduler": "到達予約",
    "routes": "個体の経路と閉鎖",
    "ledger": "容量の占有と競合領域の流れ",
    "households": "世帯と住民の所属",
    "treasury": "都市の資金（保存の対象）"
  },
  "処理": ["部品を保持する", "空の都市を部品ごとに作る"],
  "補足": ["部品はすべて同じキューを参照する", "個々の部品の整合は各部品の検査で守る"]
}
*/
final class WorldParts(
    val clock: SimulationClock,
    val registry: GroupRegistry,
    val queue: EventQueue,
    val graph: TrafficGraph,
    val layout: CityLayout,
    val zoning: ZoningMap,
    val lifecycle: BuildingLifecycle,
    val scheduler: ArrivalScheduler,
    val routes: TripRouteTable,
    val ledger: CapacityLedger,
    val households: HouseholdRegistry,
    val treasury: Treasury = Treasury(0L),
) {
    companion object {
        // 空室から放棄までの既定の時間（仮の値。バランスデータで決めて置き換える）
        const val DEFAULT_ABANDON_AFTER_MS = 86_400_000L

        /*
        {
          "責務": { "empty": "道路も建物も経路もない都市を、与えた時計・個体・キューと地形の上に作る" },
          "処理": ["与えた地形（既定は1x1）と空の網を作る", "各部品を同じキューの上に作る"],
          "引数": { "clock": "時計", "registry": "個体", "queue": "イベントキュー", "terrain": "地形（既定は1x1）" },
          "戻り値": { "parts": "空の都市の部品" }
        }
        */
        fun empty(
            clock: SimulationClock,
            registry: GroupRegistry,
            queue: EventQueue,
            terrain: TerrainGrid = TerrainGrid(1, 1, emptySet()),
            abandonAfterMs: Long = DEFAULT_ABANDON_AFTER_MS,
            treasury: Treasury = Treasury(0L),
        ): WorldParts {
            val graph = TrafficGraph.create(emptyList(), emptyList(), emptySet())
            val layout = CityLayout(terrain)
            val zoning = ZoningMap()
            return WorldParts(
                clock,
                registry,
                queue,
                graph,
                layout,
                zoning,
                BuildingLifecycle(queue, layout, zoning, clock, abandonAfterMs),
                ArrivalScheduler(queue),
                TripRouteTable(),
                CapacityLedger(graph),
                HouseholdRegistry(),
                treasury,
            )
        }
    }
}
