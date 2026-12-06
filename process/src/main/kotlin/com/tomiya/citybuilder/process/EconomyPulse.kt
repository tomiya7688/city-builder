package com.tomiya.citybuilder.process

/*
{
  "責務": { "EconomyPulse": "経済の期間が終わるたびに、工業の製造を一回行い、工業の在庫を商業の店舗へ補充する（時刻から決まる期間で動く）" },
  "フィールド": {
    "lifecycle": "建物の状態（参照のみ。稼働中の工業と商業を数える）",
    "ledger": "在庫の台帳（在庫を動かす）",
    "manufacturing": "製造（期間ごとに一回行う）",
    "purchases": "購買の計画（商品ごとの不足を求める）",
    "storeSlotUnits": "店舗一軒の在庫の上限の基準値（購買の計画の枠と同じ値を渡す）",
    "periodMs": "経済の期間の長さ（1以上）",
    "growth": "店舗の成長（枠を成長の倍率で補正する。無い場合は基準値のまま）"
  },
  "処理": [
    "締まった期間の数だけ、製造と補充を一回ずつ行う",
    "商品ごとに、不足・工業の在庫・店舗の空きの一番小さい量を求める",
    "工業の在庫から求めた量を取り、店舗の空きへ順に入れる（移動は即時。輸送の時間は後続）"
  ],
  "副作用": { "ledger": "製造と補充で在庫が変わる" },
  "エラー": { "IllegalArgumentException": "期間が1未満、店舗の枠が負、締める期間が負" },
  "補足": [
    "期間の数は時刻から求めるので、締め済みの数は WorldStepRunner が持つ（財政と同じ考え方）",
    "補充は在庫の移動だけで、代金と輸送の時間は後続",
    "店舗の空きは店舗一軒の枠（成長で補正した値）から現在の在庫を引いた値。購買の計画の供給と同じ枠を使う",
    "補充するのは購買の需要がある商品（既定では食料と日用品）。工業素材を店舗へ流すかは、購買の量の既定値で決める"
  ]
}
*/
final class EconomyPulse(
    private val lifecycle: BuildingLifecycle,
    private val ledger: InventoryLedger,
    private val manufacturing: Manufacturing,
    private val purchases: PurchasePlan,
    private val storeSlotUnits: Long,
    val periodMs: Long,
    private val growth: BuildingGrowth? = null,
) {
    init {
        // 期間は1以上、店舗の枠は0以上
        require(periodMs >= 1L) { "経済の期間は 1 以上である必要があります: $periodMs" }
        require(storeSlotUnits >= 0L) { "店舗の枠は 0 以上である必要があります: $storeSlotUnits" }
    }

    /*
    {
      "責務": { "settle": "締まった期間の数だけ、製造と補充を一回ずつ行う" },
      "処理": ["期間の数だけ繰り返す", "製造を一回行う", "商品ごとに補充する"],
      "引数": { "periods": "締める期間の数" },
      "副作用": { "ledger": "在庫が変わる" },
      "エラー": { "IllegalArgumentException": "期間の数が負" }
    }
    */
    fun settle(periods: Long) {
        require(periods >= 0L) { "締める期間の数は 0 以上である必要があります: $periods" }
        for (i in 0L until periods) {
            manufacturing.runStep()
            GoodCategory.entries.forEach { restock(it) }
        }
    }

    /*
    {
      "責務": { "restock": "一商品の不足を、工業の在庫から店舗の空きへ移す" },
      "処理": [
        "不足が正でなければ何もしない",
        "工業の在庫の合計と店舗の空きの合計を求め、不足・在庫・空きの一番小さい量を決める",
        "工業の在庫から決めた量を、工業を ID 順に取る",
        "取った量を、店舗を ID 順に空きまで入れる"
      ],
      "引数": { "good": "商品" },
      "副作用": { "ledger": "工業の在庫を減らし、店舗の在庫を増やす" }
    }
    */
    private fun restock(good: GoodCategory) {
        val need = purchases.shortage(good)
        if (need <= 0L) return
        val factories = lifecycle.exportBuildings()
            .filter { it.use == ZoneUse.INDUSTRIAL && it.state == BuildingState.OPERATING }
            .sortedBy { it.id.raw }
        val stores = lifecycle.exportBuildings()
            .filter { it.use == ZoneUse.COMMERCIAL && it.state == BuildingState.OPERATING }
            .sortedBy { it.id.raw }
        val available = factories.sumOf { ledger.stockAt(it.id, good) }
        val room = stores.sumOf { maxOf(0L, slotOf(it.id) - ledger.stockAt(it.id, good)) }
        val amount = minOf(need, available, room)
        if (amount <= 0L) return
        takeFrom(factories.map { it.id }, good, amount)
        putInto(stores.map { it.id }, good, amount)
    }

    /*
    {
      "責務": { "slotOf": "店舗一軒の枠を、成長で補正した値として返す" },
      "処理": ["成長が無ければ基準値を返す", "成長があれば基準値を補正した値を返す"],
      "引数": { "building": "店舗の建物ID" },
      "戻り値": { "slot": "店舗の枠" }
    }
    */
    private fun slotOf(building: BuildingId): Long = growth?.scaled(building, storeSlotUnits) ?: storeSlotUnits

    /*
    {
      "責務": { "takeFrom": "建物の順に、指定の量を在庫から取る" },
      "処理": ["建物ごとに、残りの量と在庫の小さい方を取る", "残りが0になれば止める"],
      "引数": { "buildings": "取る建物の ID 順の一覧", "good": "商品", "amount": "取る量（取れる量の合計以下）" },
      "副作用": { "ledger": "在庫を減らす" }
    }
    */
    private fun takeFrom(buildings: List<BuildingId>, good: GoodCategory, amount: Long) {
        var left = amount
        for (building in buildings) {
            if (left <= 0L) break
            val take = minOf(left, ledger.stockAt(building, good))
            if (take > 0L) ledger.consume(building, good, take)
            left -= take
        }
    }

    /*
    {
      "責務": { "putInto": "建物の順に、指定の量を空きまで在庫へ入れる" },
      "処理": ["建物ごとに、残りの量と空きの小さい方を入れる", "残りが0になれば止める"],
      "引数": { "buildings": "入れる店舗の ID 順の一覧", "good": "商品", "amount": "入れる量（空きの合計以下）" },
      "副作用": { "ledger": "在庫を増やす" }
    }
    */
    private fun putInto(buildings: List<BuildingId>, good: GoodCategory, amount: Long) {
        var left = amount
        for (building in buildings) {
            if (left <= 0L) break
            val put = minOf(left, maxOf(0L, slotOf(building) - ledger.stockAt(building, good)))
            if (put > 0L) ledger.deposit(building, good, put)
            left -= put
        }
    }
}
