package com.tomiya.citybuilder.process

/*
{
  "責務": { "PortKind": "域外接続拠点の種類を表す（#32・#47）" }
}
*/
enum class PortKind {
    AIRPORT,
    HARBOR,
    INTERCITY_RAIL,
    HIGHWAY,
}

/*
{
  "責務": { "ExternalPortLedger": "域外接続拠点ごとの輸出入貨物量と来訪者数を記録する（#32・#47 基盤）" }
}
*/
final class ExternalPortLedger {
    private val imports = HashMap<GoodCategory, Long>()
    private val exports = HashMap<GoodCategory, Long>()
    private var visitors = 0L

    /*
    {
      "責務": { "recordImport": "域外からの輸入量を記録する" },
      "エラー": { "IllegalArgumentException": "amount が 0 未満" }
    }
    */
    fun recordImport(good: GoodCategory, amount: Long) {
        require(amount >= 0L) { "輸入量は 0 以上である必要があります: $amount" }
        imports[good] = (imports[good] ?: 0L) + amount
    }

    /*
    {
      "責務": { "recordExport": "域外への輸出量を記録する" },
      "エラー": { "IllegalArgumentException": "amount が 0 未満" }
    }
    */
    fun recordExport(good: GoodCategory, amount: Long) {
        require(amount >= 0L) { "輸出量は 0 以上である必要があります: $amount" }
        exports[good] = (exports[good] ?: 0L) + amount
    }

    /*
    {
      "責務": { "recordVisitors": "域外からの来訪者数を加算する" },
      "エラー": { "IllegalArgumentException": "count が 0 未満" }
    }
    */
    fun recordVisitors(count: Long) {
        require(count >= 0L) { "来訪者数は 0 以上である必要があります: $count" }
        visitors += count
    }

    /*
    {
      "責務": { "netTrade": "指定商品の純輸出量（輸出 - 輸入）を返す" }
    }
    */
    fun netTrade(good: GoodCategory): Long = (exports[good] ?: 0L) - (imports[good] ?: 0L)

    /*
    {
      "責務": { "totalVisitors": "累計来訪者数を返す" }
    }
    */
    fun totalVisitors(): Long = visitors

    /*
    {
      "責務": { "exportImports": "商品ごとの輸入量の写しを返す（保存用）" }
    }
    */
    fun exportImports(): Map<GoodCategory, Long> = imports.toMap()

    /*
    {
      "責務": { "exportExports": "商品ごとの輸出量の写しを返す（保存用）" }
    }
    */
    fun exportExports(): Map<GoodCategory, Long> = exports.toMap()
}
