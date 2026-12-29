package com.tomiya.citybuilder.process

/*
{
  "責務": { "CityMilestone": "都市の成長段階の到達条件を保持する（#60 基盤）" },
  "フィールド": {
    "id": "段階識別子",
    "requiredPopulation": "必要人口（0以上）",
    "requiredBalance": "必要資金（0以上）"
  }
}
*/
final data class CityMilestone(
    val id: String,
    val requiredPopulation: Int,
    val requiredBalance: Long,
) {
    init {
        require(id.isNotBlank()) { "段階識別子は空にできません" }
        require(requiredPopulation >= 0) { "必要人口は 0 以上である必要があります: $requiredPopulation" }
        require(requiredBalance >= 0L) { "必要資金は 0 以上である必要があります: $requiredBalance" }
    }
}

/*
{
  "責務": { "MilestoneTracker": "人口と資金の到達に応じて成長段階を一度だけ解放する（#60）" }
}
*/
final class MilestoneTracker(
    private val milestones: List<CityMilestone>,
) {
    private val unlocked = LinkedHashSet<String>()

    /*
    {
      "責務": { "evaluate": "現在の人口・資金で新たに到達した段階を解放して返す" },
      "戻り値": { "List<String>": "今回の評価で新しく解放された段階ID一覧" }
    }
    */
    fun evaluate(population: Int, balance: Long): List<String> {
        val newlyUnlocked = ArrayList<String>()
        for (milestone in milestones) {
            if (milestone.id in unlocked) continue
            if (population >= milestone.requiredPopulation && balance >= milestone.requiredBalance) {
                unlocked.add(milestone.id)
                newlyUnlocked.add(milestone.id)
            }
        }
        return newlyUnlocked
    }

    /*
    {
      "責務": { "unlockedIds": "現在解放済みの段階ID集合の写しを返す" }
    }
    */
    fun unlockedIds(): Set<String> = unlocked.toSet()
}
