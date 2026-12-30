package com.tomiya.citybuilder.process

/*
{
  "責務": { "DisasterKind": "災害の種類を表す（#53）" }
}
*/
enum class DisasterKind {
    FLOOD,
    EARTHQUAKE,
    STORM,
}

/*
{
  "責務": { "DisasterId": "災害発生件名を識別する値" },
  "フィールド": { "raw": "災害番号（1以上）" }
}
*/
@JvmInline
value class DisasterId(val raw: Long) {
    init {
        require(raw >= 1L) { "DisasterId は 1 以上である必要があります: $raw" }
    }
}

/*
{
  "責務": { "DisasterIncident": "発生した 1 件の災害の種別・深刻度・影響建物・解決状態を保持する" }
}
*/
final data class DisasterIncident(
    val id: DisasterId,
    val kind: DisasterKind,
    val severity: Int,
    val affectedBuildings: Set<BuildingId>,
    val active: Boolean,
) {
    init {
        require(severity in 1..100) { "深刻度は 1〜100 の範囲である必要があります: $severity" }
    }
}

/*
{
  "責務": { "DisasterTracker": "進行中の災害と影響を受けた建物の履歴を管理する（#53 基盤）" }
}
*/
final class DisasterTracker {
    private val incidents = LinkedHashMap<DisasterId, DisasterIncident>()

    /*
    {
      "責務": { "trigger": "新しい災害を発生状態として記録する" },
      "エラー": { "IllegalArgumentException": "同じ DisasterId が既に登録済み" }
    }
    */
    fun trigger(id: DisasterId, kind: DisasterKind, severity: Int, affectedBuildings: Set<BuildingId>) {
        require(id !in incidents) { "災害IDが既に登録されています: ${id.raw}" }
        incidents[id] = DisasterIncident(id, kind, severity, affectedBuildings.toSet(), active = true)
    }

    /*
    {
      "責務": { "resolve": "指定した災害を復旧済みに切り替える" },
      "戻り値": { "Boolean": "進行中から解決できたら true" }
    }
    */
    fun resolve(id: DisasterId): Boolean {
        val current = incidents[id] ?: return false
        if (!current.active) return false
        incidents[id] = current.copy(active = false)
        return true
    }

    /*
    {
      "責務": { "activeIncidents": "現在進行中の災害一覧を番号昇順で返す" }
    }
    */
    fun activeIncidents(): List<DisasterIncident> =
        incidents.values.filter { it.active }.sortedBy { it.id.raw }

    /*
    {
      "責務": { "activeAffectedBuildings": "進行中の災害の影響を受けている建物ID集合を返す" }
    }
    */
    fun activeAffectedBuildings(): Set<BuildingId> =
        activeIncidents().flatMap { it.affectedBuildings }.toSet()

    /*
    {
      "責務": { "exportAll": "全災害記録を番号昇順で返す（保存用）" }
    }
    */
    fun exportAll(): List<DisasterIncident> =
        incidents.values.sortedBy { it.id.raw }

    /*
    {
      "責務": { "restoreIncident": "保存済みの災害記録を状態込みで復元する（復元専用）" }
    }
    */
    fun restoreIncident(incident: DisasterIncident) {
        require(incident.id !in incidents) { "災害IDが重複しています: ${incident.id.raw}" }
        incidents[incident.id] = incident
    }
}
