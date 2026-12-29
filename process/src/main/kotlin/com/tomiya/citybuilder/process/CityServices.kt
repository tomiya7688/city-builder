package com.tomiya.citybuilder.process

/*
{
  "責務": { "PublicServiceKind": "Phase 2 の公共サービスの種類を区別する" },
  "補足": ["医療(#38)・警察(#40)・消防(#41)・ごみ収集(#36)に対応"]
}
*/
enum class PublicServiceKind {
    HEALTH,
    POLICE,
    FIRE,
    WASTE,
}

/*
{
  "責務": { "ServiceStatus": "単一公共サービスの能力・需要・不足・充足レベルを保持する" },
  "フィールド": {
    "kind": "サービスの種類",
    "totalCapacity": "全稼働施設の合計処理能力（0以上）",
    "totalDemand": "都市の総需要量（0以上）",
    "deficit": "不足量（需要 - 能力、0未満は0）",
    "level": "充足レベル（AVAILABLE / LIMITED / UNAVAILABLE）"
  }
}
*/
final data class ServiceStatus(
    val kind: PublicServiceKind,
    val totalCapacity: Long,
    val totalDemand: Long,
    val deficit: Long,
    val level: UtilityLevel,
)

/*
{
  "責務": { "CityServices": "医療・警察・消防・ごみ収集の施設定員と需要・充足状態を管理する（Phase 2 基盤）" },
  "フィールド": {
    "capacities": "サービス種別ごとの施設能力マップ（非公開）",
    "demands": "サービス種別ごとの需要量（非公開）"
  },
  "処理": [
    "施設の処理能力を登録・削除する",
    "サービス需要を設定する",
    "能力と需要の差から充足レベルと不足量を返す"
  ],
  "エラー": { "IllegalArgumentException": "能力または需要が負の値" }
}
*/
final class CityServices {
    private val capacities = PublicServiceKind.entries.associateWith { HashMap<BuildingId, Long>() }
    private val demands = PublicServiceKind.entries.associateWith { 0L }.toMutableMap()

    /*
    {
      "責務": { "setFacilityCapacity": "公共サービス施設の処理能力を設定する" },
      "引数": {
        "kind": "サービスの種類",
        "id": "施設の建物ID",
        "capacity": "処理能力（0以上）"
      },
      "エラー": { "IllegalArgumentException": "capacity が負の値" }
    }
    */
    fun setFacilityCapacity(kind: PublicServiceKind, id: BuildingId, capacity: Long) {
        require(capacity >= 0L) { "処理能力は 0 以上である必要があります: $capacity" }
        capacities.getValue(kind)[id] = capacity
    }

    /*
    {
      "責務": { "removeFacility": "建物を全公共サービスの施設一覧から削除する" },
      "引数": { "id": "削除する建物ID" }
    }
    */
    fun removeFacility(id: BuildingId) {
        for (map in capacities.values) {
            map.remove(id)
        }
    }

    /*
    {
      "責務": { "setDemand": "サービス種別の総需要を設定する" },
      "引数": {
        "kind": "サービスの種類",
        "amount": "需要量（0以上）"
      },
      "エラー": { "IllegalArgumentException": "amount が負の値" }
    }
    */
    fun setDemand(kind: PublicServiceKind, amount: Long) {
        require(amount >= 0L) { "需要量は 0 以上である必要があります: $amount" }
        demands[kind] = amount
    }

    /*
    {
      "責務": { "status": "指定した公共サービスの現在の充足状態を返す" },
      "引数": { "kind": "サービスの種類" },
      "戻り値": { "ServiceStatus": "能力・需要・不足・レベル" }
    }
    */
    fun status(kind: PublicServiceKind): ServiceStatus {
        val totalCapacity = capacities.getValue(kind).values.sum()
        val totalDemand = demands.getValue(kind)
        val deficit = if (totalDemand > totalCapacity) totalDemand - totalCapacity else 0L
        val level = classifyLevel(totalCapacity, totalDemand)
        return ServiceStatus(kind, totalCapacity, totalDemand, deficit, level)
    }

    /*
    {
      "責務": { "allStatuses": "全公共サービスの充足状態を定義順で返す" },
      "戻り値": { "List<ServiceStatus>": "全サービスの充足状態一覧" }
    }
    */
    fun allStatuses(): List<ServiceStatus> = PublicServiceKind.entries.map { status(it) }

    /*
    {
      "責務": { "exportFacilities": "登録済み公共サービス施設の能力一覧を昇順で返す（保存用）" }
    }
    */
    fun exportFacilities(): List<Triple<PublicServiceKind, BuildingId, Long>> {
        val out = ArrayList<Triple<PublicServiceKind, BuildingId, Long>>()
        for (kind in PublicServiceKind.entries) {
            val entries = capacities.getValue(kind).entries.sortedBy { it.key.raw }
            for ((id, cap) in entries) {
                out.add(Triple(kind, id, cap))
            }
        }
        return out
    }

    /*
    {
      "責務": { "exportDemands": "サービス種別ごとの総需要の写しを返す（保存用）" }
    }
    */
    fun exportDemands(): Map<PublicServiceKind, Long> = demands.toMap()

    /*
    {
      "責務": { "classifyLevel": "総能力と総需要から充足レベルを判定する" },
      "引数": {
        "totalCapacity": "総処理能力",
        "totalDemand": "総需要"
      },
      "戻り値": { "UtilityLevel": "充足レベル" }
    }
    */
    private fun classifyLevel(totalCapacity: Long, totalDemand: Long): UtilityLevel {
        if (totalCapacity <= 0L) return if (totalDemand == 0L) UtilityLevel.AVAILABLE else UtilityLevel.UNAVAILABLE
        if (totalCapacity >= totalDemand) return UtilityLevel.AVAILABLE
        return UtilityLevel.LIMITED
    }
}
