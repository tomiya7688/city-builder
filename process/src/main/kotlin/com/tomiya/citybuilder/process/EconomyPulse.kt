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
    "商品ごとに、前の期間に出荷した輸送中の商品を店舗の空きへ届け、不足から工業の在庫を次の期間の輸送中へ出荷する"
  ],
  "副作用": { "ledger": "製造と輸送（出荷・到着）で在庫と輸送中が変わる" },
  "エラー": { "IllegalArgumentException": "期間が1未満、店舗の枠が負、締める期間が負" },
  "補足": [
    "期間の数は時刻から求めるので、締め済みの数は WorldStepRunner が持つ（財政と同じ考え方）",
    "補充は在庫と輸送中の移動だけで、代金と距離による輸送時間は後続",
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
      "責務": { "restock": "一商品の輸送を、到着・出荷の順に一回行う（輸送は一経済期間かかる）" },
      "処理": [
        "輸送中の商品を、店舗の空きへ ID 順に到着させる（前の期間に出荷した分）",
        "不足から輸送中を引いた量が正でなければ、出荷はしない",
        "工業の在庫の合計と店舗の空きの合計から、出荷の量を決める",
        "工業の在庫から決めた量を、工業を ID 順に輸送中へ出荷する"
      ],
      "引数": { "good": "商品" },
      "副作用": { "ledger": "輸送中が増減し、店舗の在庫と工業の在庫が変わる" },
      "補足": ["出荷した商品は、次の期間の締めで到着する。輸送中は在庫に数えない（二重に数えない）"]
    }
    */
    private fun restock(good: GoodCategory) {
        deliverShipments(good)
        val stores = lifecycle.exportBuildings()
            .filter { it.use == ZoneUse.COMMERCIAL && it.state == BuildingState.OPERATING }
            .sortedBy { it.id.raw }
        val need = purchases.shortage(good) - ledger.inTransit(good)
        if (need <= 0L) return
        val factories = lifecycle.exportBuildings()
            .filter { it.use == ZoneUse.INDUSTRIAL && it.state == BuildingState.OPERATING }
            .sortedBy { it.id.raw }
        val available = factories.sumOf { ledger.stockAt(it.id, good) }
        val room = stores.sumOf { maxOf(0L, slotOf(it.id) - ledger.stockAt(it.id, good)) }
        val amount = minOf(need, available, room)
        if (amount <= 0L) return
        shipFrom(factories.map { it.id }, good, amount)
    }

    /*
    {
      "責務": { "deliverShipments": "輸送中の商品を、店舗の空きまで ID 順に到着させる" },
      "処理": ["店舗を ID 順に調べ、空きと輸送中の小さい方を到着させる", "輸送中が無くなった時点で止める（空きが無い店舗は到着が0で、次の店舗へ進む）"],
      "引数": { "good": "商品" },
      "副作用": { "ledger": "輸送中が減り、店舗の在庫が増える" },
      "補足": ["空きが無ければ輸送中のまま残す（商品は失わない）"]
    }
    */
    private fun deliverShipments(good: GoodCategory) {
        val stores = lifecycle.exportBuildings()
            .filter { it.use == ZoneUse.COMMERCIAL && it.state == BuildingState.OPERATING }
            .sortedBy { it.id.raw }
        for (store in stores) {
            val onRoad = ledger.inTransit(good)
            if (onRoad <= 0L) return
            val room = maxOf(0L, slotOf(store.id) - ledger.stockAt(store.id, good))
            val arrive = minOf(onRoad, room)
            if (arrive > 0L) ledger.arriveShipment(store.id, good, arrive)
        }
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
      "責務": { "shipFrom": "建物の順に、指定の量を在庫から輸送中へ出荷する" },
      "処理": ["建物ごとに、残りの量と在庫の小さい方を出荷する", "残りが0になれば止める"],
      "引数": { "buildings": "出荷する工業の ID 順の一覧", "good": "商品", "amount": "出荷する量（在庫の合計以下）" },
      "副作用": { "ledger": "在庫を減らし、輸送中を増やす" }
    }
    */
    private fun shipFrom(buildings: List<BuildingId>, good: GoodCategory, amount: Long) {
        var left = amount
        for (building in buildings) {
            if (left <= 0L) break
            val take = minOf(left, ledger.stockAt(building, good))
            if (take > 0L) ledger.startShipment(building, good, take)
            left -= take
        }
    }
}
