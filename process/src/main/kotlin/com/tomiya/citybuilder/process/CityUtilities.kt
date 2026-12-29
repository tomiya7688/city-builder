package com.tomiya.citybuilder.process

/*
{
  "責務": { "UtilitySummary": "単一インフラ種別ごとの全体集計（表示用・読み取り専用）を保持する" },
  "フィールド": {
    "kind": "インフラの種類",
    "totalSupply": "全成分の総供給量",
    "totalDemand": "全成分の総需要量",
    "totalDeficit": "各成分の不足量の合計",
    "unavailableNodes": "供給なし状態の建物数"
  }
}
*/
final data class UtilitySummary(
    val kind: UtilityKind,
    val totalSupply: Long,
    val totalDemand: Long,
    val totalDeficit: Long,
    val unavailableNodes: Int,
)

/*
{
  "責務": { "CityUtilities": "都市の電力・上水・下水の 3 つの独立した接続網をまとめて保持する" },
  "フィールド": {
    "networks": "インフラ種類ごとの接続網（非公開）"
  },
  "処理": [
    "種類ごとの接続網を返す",
    "種類ごとの集計値を返す",
    "建物撤去時に全系統からノードを外す"
  ],
  "補足": ["各系統は独立しており、一方の接続でもう一方を満たさない"]
}
*/
final class CityUtilities {
    private val networks: Map<UtilityKind, UtilityNetwork> = mapOf(
        UtilityKind.POWER to UtilityNetwork(UtilityKind.POWER),
        UtilityKind.WATER to UtilityNetwork(UtilityKind.WATER),
        UtilityKind.SEWAGE to UtilityNetwork(UtilityKind.SEWAGE),
    )

    /*
    {
      "責務": { "network": "指定した種類の接続網を返す" },
      "引数": { "kind": "インフラの種類" },
      "戻り値": { "UtilityNetwork": "対応する接続網" }
    }
    */
    fun network(kind: UtilityKind): UtilityNetwork =
        networks[kind] ?: throw IllegalStateException("未登録のインフラ種類です: $kind")

    /*
    {
      "責務": { "removeBuilding": "建物を電力・上水・下水のすべての接続網から外す" },
      "引数": { "id": "削除する建物ID" },
      "副作用": { "networks": "全系統から対象ノードと辺を削除する" }
    }
    */
    fun removeBuilding(id: BuildingId) {
        for (network in networks.values) {
            network.removeNode(id)
        }
    }

    /*
    {
      "責務": { "summary": "指定した種類の全接続成分の供給・需要・不足・停止建物数を集計する" },
      "引数": { "kind": "インフラの種類" },
      "戻り値": { "UtilitySummary": "集計結果" }
    }
    */
    fun summary(kind: UtilityKind): UtilitySummary {
        val components = network(kind).components()
        var totalSupply = 0L
        var totalDemand = 0L
        var totalDeficit = 0L
        var unavailableNodes = 0
        for (component in components) {
            totalSupply += component.totalSupply
            totalDemand += component.totalDemand
            totalDeficit += component.deficit
            if (component.level == UtilityLevel.UNAVAILABLE) {
                unavailableNodes += component.nodes.size
            }
        }
        return UtilitySummary(kind, totalSupply, totalDemand, totalDeficit, unavailableNodes)
    }
}
