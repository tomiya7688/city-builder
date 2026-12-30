package com.tomiya.citybuilder.process

/*
{
  "責務": { "DistrictId": "都市内の地区を識別する値" },
  "フィールド": { "raw": "地区番号（1以上）" }
}
*/
@JvmInline
value class DistrictId(val raw: Long) {
    init {
        require(raw >= 1L) { "DistrictId は 1 以上である必要があります: $raw" }
    }
}

/*
{
  "責務": { "DistrictPolicy": "地区ごとの政策設定（税率調整・環境配慮・公共サービス優先）を保持する（#50）" },
  "フィールド": {
    "taxAdjustmentPercent": "基本税率への増減（%・整数）",
    "ecoFriendly": "環境負荷抑制政策を有効にするか",
    "priorityServices": "不足時に優先して資源を割り当てるか"
  }
}
*/
final data class DistrictPolicy(
    val taxAdjustmentPercent: Int = 0,
    val ecoFriendly: Boolean = false,
    val priorityServices: Boolean = false,
)

/*
{
  "責務": { "DistrictRegistry": "地区の登録、建物の地区割り当て、地区政策の管理を行う（#50 基盤）" },
  "フィールド": {
    "policies": "地区IDごとの政策（非公開）",
    "buildingDistrict": "建物IDから所属地区への対応（非公開）"
  }
}
*/
final class DistrictRegistry {
    private val policies = LinkedHashMap<DistrictId, DistrictPolicy>()
    private val buildingDistrict = HashMap<BuildingId, DistrictId>()

    /*
    {
      "責務": { "setPolicy": "地区を登録または政策を更新する" }
    }
    */
    fun setPolicy(id: DistrictId, policy: DistrictPolicy) {
        policies[id] = policy
    }

    /*
    {
      "責務": { "policyOf": "指定地区の政策を返す。未登録なら null" }
    }
    */
    fun policyOf(id: DistrictId): DistrictPolicy? = policies[id]

    /*
    {
      "責務": { "assignBuilding": "建物を登録済み地区へ所属させる" },
      "エラー": { "IllegalArgumentException": "未登録の地区ID" }
    }
    */
    fun assignBuilding(building: BuildingId, district: DistrictId) {
        require(district in policies) { "未登録の地区です: ${district.raw}" }
        buildingDistrict[building] = district
    }

    /*
    {
      "責務": { "districtOf": "建物が所属する地区IDを返す。未所属なら null" }
    }
    */
    fun districtOf(building: BuildingId): DistrictId? = buildingDistrict[building]

    /*
    {
      "責務": { "policyForBuilding": "建物に適用される地区政策を返す。未所属なら null" }
    }
    */
    fun policyForBuilding(building: BuildingId): DistrictPolicy? {
        val district = buildingDistrict[building] ?: return null
        return policies[district]
    }

    /*
    {
      "責務": { "exportPolicies": "地区政策の写しを返す（保存用）" }
    }
    */
    fun exportPolicies(): Map<DistrictId, DistrictPolicy> = policies.toMap()

    /*
    {
      "責務": { "exportAssignments": "建物の地区割当の写しを返す（保存用）" }
    }
    */
    fun exportAssignments(): Map<BuildingId, DistrictId> = buildingDistrict.toMap()
}
