package com.tomiya.citybuilder.process

/*
{
  "責務": { "UtilityCoupling": "電力状態に応じて上水・下水設備の実効供給量を連動させ、有限回の収束で評価する" },
  "フィールド": {
    "utilities": "都市の電力・上水・下水の接続網（参照と更新）",
    "baseSupply": "各設備の定格供給量（電力遮断から復旧する時に戻す）"
  },
  "処理": [
    "電力が必要な上水・下水設備の定格供給量を記録する",
    "電力網が UNAVAILABLE の設備の実効供給量を 0 に落とし、復旧時は定格に戻す",
    "1 回の評価で位相順（POWER -> WATER -> SEWAGE）に収束させて無限往復を防ぐ"
  ],
  "補足": ["CITY_SERVICES_ENVIRONMENT §2 の停電→ポンプ停止→断水の因果連動に対応"]
}
*/
final class UtilityCoupling(
    private val utilities: CityUtilities,
) {
    private val baseSupply = HashMap<Pair<UtilityKind, BuildingId>, Long>()

    /*
    {
      "責務": { "registerPump": "電力供給に依存する上水または下水設備の定格供給量を登録する" },
      "引数": {
        "kind": "対象インフラ（WATER または SEWAGE）",
        "id": "設備の建物ID",
        "capacity": "通電時の定格供給量（0以上）"
      },
      "エラー": { "IllegalArgumentException": "POWER を指定した、または capacity が負" }
    }
    */
    fun registerPump(kind: UtilityKind, id: BuildingId, capacity: Long) {
        require(kind != UtilityKind.POWER) { "電力設備自身はポンプとして登録できません" }
        require(capacity >= 0L) { "定格供給量は 0 以上である必要があります: $capacity" }
        baseSupply[kind to id] = capacity
        utilities.network(kind).setSupply(id, capacity)
    }

    /*
    {
      "責務": { "reconcile": "電力の供給状態に合わせて上水・下水設備の実効供給量を一回だけ更新する" },
      "戻り値": { "List<Pair<UtilityKind, BuildingId>>": "実効供給量が変化した設備一覧（昇順）" }
    }
    */
    fun reconcile(): List<Pair<UtilityKind, BuildingId>> {
        val power = utilities.network(UtilityKind.POWER)
        val changed = ArrayList<Pair<UtilityKind, BuildingId>>()
        val sortedEntries = baseSupply.entries.sortedWith(compareBy({ it.key.first.ordinal }, { it.key.second.raw }))
        for ((key, rated) in sortedEntries) {
            val (kind, id) = key
            val powered = power.statusOf(id).level != UtilityLevel.UNAVAILABLE
            val target = if (powered) rated else 0L
            val current = utilities.network(kind).exportNodes().firstOrNull { it.building == id }?.supply ?: 0L
            if (current == target) continue
            utilities.network(kind).setSupply(id, target)
            changed.add(key)
        }
        return changed
    }
}
