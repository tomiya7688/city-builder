package com.tomiya.citybuilder.process

/*
{
  "責務": { "InventoryLedger": "建物ごとの商品の在庫と、輸送中の商品を、整数の台帳で持つ（POPULATION_ECONOMY §4 の在庫の数え方）" },
  "フィールド": {
    "stock": "建物と商品の組ごとの在庫（非公開）",
    "transit": "商品ごとの輸送中の数（非公開）"
  },
  "処理": [
    "在庫は入れる・出す・輸送を始める・輸送を終えて入れる、の四つの操作で変える",
    "輸送を始めると出発元から引き、輸送中に置く（同じ荷物を二重に数えない）"
  ],
  "副作用": { "stock": "操作で変わる", "transit": "操作で変わる" },
  "エラー": { "IllegalArgumentException": "数量が1未満、在庫や輸送中の数が足りない" },
  "補足": ["数量は整数の単位だけを扱う", "在庫と輸送中の合計は、操作の前後で変わらない（輸送は数を移すだけ）"]
}
*/
final class InventoryLedger {
    // 建物と商品の組 → 在庫の数
    private val stock = HashMap<Pair<BuildingId, GoodCategory>, Long>()
    // 商品 → 輸送中の数
    private val transit = HashMap<GoodCategory, Long>()

    /*
    {
      "責務": { "stockAt": "建物にある商品の在庫を返す" },
      "処理": ["組の在庫を引き、無ければ0"],
      "引数": { "building": "建物ID", "good": "商品" },
      "戻り値": { "stock": "在庫の数" }
    }
    */
    fun stockAt(building: BuildingId, good: GoodCategory): Long = stock[Pair(building, good)] ?: 0L

    /*
    {
      "責務": { "deposit": "建物に商品を入れる（生産や搬入の結果）" },
      "処理": ["数量が1以上か確かめる", "在庫に足す"],
      "引数": { "building": "建物ID", "good": "商品", "amount": "数量" },
      "副作用": { "stock": "在庫が増える" },
      "エラー": { "IllegalArgumentException": "数量が1未満" }
    }
    */
    fun deposit(building: BuildingId, good: GoodCategory, amount: Long) {
        require(amount >= 1L) { "数量は 1 以上である必要があります: $amount" }
        val key = Pair(building, good)
        stock[key] = (stock[key] ?: 0L) + amount
    }

    /*
    {
      "責務": { "consume": "建物の在庫から商品を使う（加工の原料に使う。輸送はしない）" },
      "処理": ["数量が1以上で、在庫が足りるか確かめる", "在庫から引く"],
      "引数": { "building": "建物ID", "good": "商品", "amount": "数量" },
      "副作用": { "stock": "在庫が減る" },
      "エラー": { "IllegalArgumentException": "数量が1未満、または在庫が足りない" }
    }
    */
    fun consume(building: BuildingId, good: GoodCategory, amount: Long) {
        require(amount >= 1L) { "数量は 1 以上である必要があります: $amount" }
        val key = Pair(building, good)
        val have = stock[key] ?: 0L
        require(have >= amount) { "在庫が足りません: 持つ $have、使う $amount" }
        stock[key] = have - amount
    }

    /*
    {
      "責務": { "startShipment": "出発元の在庫から商品を引き、輸送中に置く" },
      "処理": ["数量が1以上で、在庫が足りるか確かめる", "在庫から引く", "輸送中に足す"],
      "引数": { "from": "出発元の建物ID", "good": "商品", "amount": "数量" },
      "副作用": { "stock": "出発元の在庫が減る", "transit": "輸送中が増える" },
      "エラー": { "IllegalArgumentException": "数量が1未満、または在庫が足りない" }
    }
    */
    fun startShipment(from: BuildingId, good: GoodCategory, amount: Long) {
        require(amount >= 1L) { "数量は 1 以上である必要があります: $amount" }
        val key = Pair(from, good)
        val have = stock[key] ?: 0L
        require(have >= amount) { "在庫が足りません: 在庫 $have、必要 $amount" }
        stock[key] = have - amount
        transit[good] = (transit[good] ?: 0L) + amount
    }

    /*
    {
      "責務": { "arriveShipment": "輸送中の商品を到着先の在庫に入れる" },
      "処理": ["数量が1以上で、輸送中が足りるか確かめる", "輸送中から引く", "到着先の在庫に足す"],
      "引数": { "to": "到着先の建物ID", "good": "商品", "amount": "数量" },
      "副作用": { "transit": "輸送中が減る", "stock": "到着先の在庫が増える" },
      "エラー": { "IllegalArgumentException": "数量が1未満、または輸送中が足りない" }
    }
    */
    fun arriveShipment(to: BuildingId, good: GoodCategory, amount: Long) {
        require(amount >= 1L) { "数量は 1 以上である必要があります: $amount" }
        val onRoad = transit[good] ?: 0L
        require(onRoad >= amount) { "輸送中が足りません: 輸送中 $onRoad、必要 $amount" }
        transit[good] = onRoad - amount
        val key = Pair(to, good)
        stock[key] = (stock[key] ?: 0L) + amount
    }

    /*
    {
      "責務": { "inTransit": "商品の輸送中の数を返す" },
      "処理": ["輸送中の数を引き、無ければ0"],
      "引数": { "good": "商品" },
      "戻り値": { "count": "輸送中の数" }
    }
    */
    fun inTransit(good: GoodCategory): Long = transit[good] ?: 0L

    /*
    {
      "責務": { "exportStock": "建物と商品の在庫の写しを返す（保存用）" },
      "処理": ["在庫の組と数を複製して返す"],
      "戻り値": { "stock": "建物と商品の組 → 在庫の数" }
    }
    */
    fun exportStock(): Map<Pair<BuildingId, GoodCategory>, Long> = stock.toMap()

    /*
    {
      "責務": { "exportTransit": "商品ごとの輸送中の数の写しを返す（保存用）" },
      "処理": ["輸送中の数を複製して返す"],
      "戻り値": { "transit": "商品 → 輸送中の数" }
    }
    */
    fun exportTransit(): Map<GoodCategory, Long> = transit.toMap()

    /*
    {
      "責務": { "restoreTransit": "保存から輸送中の数を戻す（復元専用。通常の輸送は startShipment を使う）" },
      "処理": ["数量が0以上か確かめ、輸送中に入れる"],
      "引数": { "good": "商品", "amount": "輸送中の数" },
      "副作用": { "transit": "輸送中が増える" },
      "エラー": { "IllegalArgumentException": "数量が負" }
    }
    */
    fun restoreTransit(good: GoodCategory, amount: Long) {
        require(amount >= 0L) { "輸送中の数は 0 以上である必要があります: $amount" }
        transit[good] = (transit[good] ?: 0L) + amount
    }

    /*
    {
      "責務": { "totalStock": "商品の在庫の合計を、建物を問わず返す（輸送中は含めない）" },
      "処理": ["その商品の建物ごとの在庫を足す"],
      "引数": { "good": "商品" },
      "戻り値": { "total": "在庫の合計" }
    }
    */
    fun totalStock(good: GoodCategory): Long =
        stock.entries.filter { it.key.second == good }.sumOf { it.value }
}
