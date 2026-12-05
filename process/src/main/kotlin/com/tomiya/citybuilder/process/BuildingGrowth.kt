package com.tomiya.citybuilder.process


/*
{
  "責務": { "BuildingGrowth": "稼働中の建物の成長（レベル）を持ち、需要バーが続けて高い建物を一段上げる（POPULATION_ECONOMY §3 と ADR-019）" },
  "フィールド": {
    "lifecycle": "建物の状態（参照のみ。稼働中の建物を数える）",
    "treasury": "資金（参照のみ。成長の費用を払う）",
    "thresholdBar": "成長の条件になる需要バー（0〜100）",
    "requiredPeriods": "条件が続けて満たされる回数（1 以上）",
    "maxLevel": "最大のレベル（1 以上）",
    "upgradeCostBase": "一段上げる費用の基準（レベルに掛ける）",
    "levels": "建物 → レベル（非公開。無ければ 1）",
    "streaks": "建物 → 条件が続けて満たされた回数（非公開）"
  },
  "処理": [
    "用途ごとの需要バーを受け取り、稼働中の建物ごとに条件の回数を数える",
    "条件が必要な回数続き、最大でなく、資金が足りる時だけ一段上げ、費用を払う",
    "条件が一度でも外れたら回数を 0 に戻す",
    "取り壊された建物の成長は捨てる"
  ],
  "副作用": { "levels": "一段上がる", "streaks": "増減する", "treasury": "費用を払う" },
  "エラー": { "IllegalArgumentException": "閾値が 0〜100 の外、回数・最大レベル・費用が不正" },
  "補足": [
    "下がることは v1 では無い（撤去と放棄で消える）",
    "同じ入力は同じ結果になる（建物IDの昇順）"
  ]
}
*/
final class BuildingGrowth(
    private val lifecycle: BuildingLifecycle,
    private val treasury: Treasury,
    private val thresholdBar: Int,
    private val requiredPeriods: Int,
    private val maxLevel: Int,
    private val upgradeCostBase: Long,
) {
    // 建物 → レベル（無ければ 1）
    private val levels = HashMap<BuildingId, Int>()
    // 建物 → 条件が続けて満たされた回数
    private val streaks = HashMap<BuildingId, Int>()

    init {
        require(thresholdBar in 0..100) { "成長の閾値は 0〜100 である必要があります: $thresholdBar" }
        require(requiredPeriods >= 1) { "条件の回数は 1 以上である必要があります: $requiredPeriods" }
        require(maxLevel >= 1) { "最大のレベルは 1 以上である必要があります: $maxLevel" }
        require(upgradeCostBase >= 0L) { "費用の基準は 0 以上である必要があります: $upgradeCostBase" }
    }

    /*
    {
      "責務": { "levelOf": "建物のレベルを返す（無ければ 1）" },
      "引数": { "id": "建物ID" },
      "戻り値": { "level": "レベル" }
    }
    */
    fun levelOf(id: BuildingId): Int = levels[id] ?: 1

    /*
    {
      "責務": { "scaled": "建物の枠（店舗・工場・就業枠など）をレベルで倍にする" },
      "処理": ["枠にレベルを掛ける"],
      "引数": { "id": "建物ID", "units": "レベル1の枠" },
      "戻り値": { "units": "レベルを掛けた枠" },
      "副作用": {}
    }
    */
    fun scaled(id: BuildingId, units: Long): Long = units * levelOf(id)

    /*
    {
      "責務": { "evaluate": "用途ごとの需要バーで、稼働中の建物の成長を一回分だけ進め、上がった建物を返す" },
      "処理": [
        "取り壊された建物の成長を捨てる",
        "稼働中の建物を建物IDの昇順に並べる",
        "用途の需要バーが閾値以上なら回数を増やし、そうでなければ 0 に戻す",
        "回数が必要数に達し、最大でなく、資金が足りるなら一段上げて費用を払い、回数を 0 に戻す"
      ],
      "引数": { "barsByUse": "用途 → 需要バー（0〜100。無い用途は条件を満たさない）" },
      "戻り値": { "upgraded": "今回一段上がった建物（昇順）" },
      "副作用": { "levels": "一段上がる", "streaks": "増減する", "treasury": "費用を払う" }
    }
    */
    fun evaluate(barsByUse: Map<ZoneUse, Int>): List<BuildingId> {
        val existing = lifecycle.exportBuildings().associateBy { it.id }
        levels.keys.retainAll { existing.containsKey(it) }
        streaks.keys.retainAll { existing.containsKey(it) }
        val upgraded = ArrayList<BuildingId>()
        for (building in existing.values.sortedBy { it.id.raw }) {
            if (building.state != BuildingState.OPERATING) {
                streaks.remove(building.id)
                continue
            }
            val bar = barsByUse[building.use]
            if (bar == null || bar < thresholdBar) {
                streaks.remove(building.id)
                continue
            }
            val count = (streaks[building.id] ?: 0) + 1
            val level = levelOf(building.id)
            val cost = upgradeCostBase * level
            if (count >= requiredPeriods && level < maxLevel && treasury.balance() >= cost) {
                treasury.spend(cost)
                levels[building.id] = level + 1
                streaks.remove(building.id)
                upgraded.add(building.id)
            } else {
                streaks[building.id] = count
            }
        }
        return upgraded
    }

    /*
    {
      "責務": { "exportState": "レベルと条件の回数の写しを、建物IDの昇順で返す（保存用）" },
      "処理": ["レベルの写しを作り、建物IDの昇順に並べる", "回数の写しを作り、建物IDの昇順に並べる"],
      "戻り値": { "levels": "建物 → レベル（レベル 1 のものは含めない）", "streaks": "建物 → 回数（0 のものは含めない）" },
      "副作用": { "なし": "読み取りのみ" }
    }
    */
    fun exportState(): Pair<Map<BuildingId, Int>, Map<BuildingId, Int>> {
        val lv = levels.filterValues { it != 1 }.toSortedMap(compareBy { it.raw })
        val st = streaks.filterValues { it != 0 }.toSortedMap(compareBy { it.raw })
        return Pair(HashMap(lv), HashMap(st))
    }

    /*
    {
      "責務": { "restoreState": "保存されたレベルと回数を、空の成長へ戻す" },
      "処理": [
        "成長が空か確かめる",
        "レベルは 1 以上、最大以下、回数は 0 以上か確かめる",
        "対象の建物が存在するか確かめる",
        "レベルと回数を戻す"
      ],
      "引数": { "levelMap": "建物 → レベル", "streakMap": "建物 → 回数" },
      "副作用": { "levels": "戻す", "streaks": "戻す" },
      "エラー": { "IllegalArgumentException": "成長が空でない、レベルや回数が範囲外、存在しない建物" }
    }
    */
    fun restoreState(levelMap: Map<BuildingId, Int>, streakMap: Map<BuildingId, Int>) {
        require(levels.isEmpty() && streaks.isEmpty()) { "成長の台帳が空ではありません" }
        val existing = lifecycle.exportBuildings().map { it.id }.toSet()
        for ((id, level) in levelMap) {
            require(level in 1..maxLevel) { "レベルが範囲外です: $level" }
            require(existing.contains(id)) { "存在しない建物の成長です: ${id.raw}" }
        }
        for ((id, count) in streakMap) {
            require(count >= 0) { "回数は 0 以上である必要があります: $count" }
            require(existing.contains(id)) { "存在しない建物の回数です: ${id.raw}" }
        }
        levels.putAll(levelMap)
        streaks.putAll(streakMap)
    }
}
