package com.tomiya.citybuilder.process

/*
{
  "責務": { "ResourceKind": "都市の自然資源・特化産業資源の種類を表す（#54）" }
}
*/
enum class ResourceKind(val renewable: Boolean) {
    ORE(false),
    OIL(false),
    FOREST(true),
    FERTILE_LAND(true),
}

/*
{
  "責務": { "CityResources": "敷地ごとの資源埋蔵量と採取・再生を管理する（#54 基盤）" }
}
*/
final class CityResources {
    private val reserves = HashMap<Pair<PlotId, ResourceKind>, Long>()

    /*
    {
      "責務": { "setReserve": "敷地の資源残量を設定する" },
      "エラー": { "IllegalArgumentException": "amount が負の値" }
    }
    */
    fun setReserve(plot: PlotId, kind: ResourceKind, amount: Long) {
        require(amount >= 0L) { "資源量は 0 以上である必要があります: $amount" }
        reserves[plot to kind] = amount
    }

    /*
    {
      "責務": { "reserveOf": "敷地の現在の資源残量を返す" }
    }
    */
    fun reserveOf(plot: PlotId, kind: ResourceKind): Long = reserves[plot to kind] ?: 0L

    /*
    {
      "責務": { "extract": "指定量まで資源を採取し、実際に採取できた量を返す（負にしない）" },
      "エラー": { "IllegalArgumentException": "requested が負の値" }
    }
    */
    fun extract(plot: PlotId, kind: ResourceKind, requested: Long): Long {
        require(requested >= 0L) { "採取要求量は 0 以上である必要があります: $requested" }
        val key = plot to kind
        val available = reserves[key] ?: 0L
        val taken = minOf(available, requested)
        reserves[key] = available - taken
        return taken
    }

    /*
    {
      "責務": { "regenerateRenewable": "再生可能資源（森林・農地）だけに再生量を加算する" },
      "エラー": { "IllegalArgumentException": "amount が負の値" }
    }
    */
    fun regenerateRenewable(amount: Long) {
        require(amount >= 0L) { "再生量は 0 以上である必要があります: $amount" }
        for (entry in reserves.entries) {
            if (entry.key.second.renewable) {
                entry.setValue(entry.value + amount)
            }
        }
    }

    /*
    {
      "責務": { "forget": "撤去した敷地の資源残量を消す（同じ番号の別の敷地へ引き継がない）" },
      "引数": { "plot": "敷地ID" }
    }
    */
    fun forget(plot: PlotId) {
        reserves.keys.removeAll { it.first == plot }
    }

    /*
    {
      "責務": { "exportReserves": "敷地ごとの資源残量を昇順で返す（保存用）" }
    }
    */
    fun exportReserves(): List<Triple<PlotId, ResourceKind, Long>> =
        reserves.entries
            .sortedWith(compareBy({ it.key.first.raw }, { it.key.second.ordinal }))
            .map { Triple(it.key.first, it.key.second, it.value) }
}
