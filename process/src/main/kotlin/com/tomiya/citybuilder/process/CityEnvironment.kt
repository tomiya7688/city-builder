package com.tomiya.citybuilder.process

/*
{
  "責務": { "PollutionKind": "環境汚染の種類を区別する（CITY_SERVICES_ENVIRONMENT §10）" }
}
*/
enum class PollutionKind {
    AIR,
    NOISE,
    SOIL,
    WATER,
}

/*
{
  "責務": { "HappinessBreakdown": "満足度（0〜100）の構成要素と総合スコアを保持する（POPULATION_ECONOMY §6）" },
  "フィールド": {
    "housing": "住宅・負担余裕（0〜100）",
    "jobs": "雇用・所得（0〜100）",
    "commute": "通勤アクセス（0〜100）",
    "services": "公共サービス（0〜100）",
    "environment": "環境・安全（0〜100）",
    "total": "加重平均の総合満足度（0〜100）"
  }
}
*/
final data class HappinessBreakdown(
    val housing: Int,
    val jobs: Int,
    val commute: Int,
    val services: Int,
    val environment: Int,
    val total: Int,
)

/*
{
  "責務": { "CityEnvironment": "建物ごとの汚染蓄積・自然減衰、満足度・地価の算出を担う（#49・#51 基盤）" },
  "フィールド": {
    "pollution": "建物IDと汚染種別ごとの蓄積量（非公開）"
  },
  "処理": [
    "汚染の加算と自然減衰（0未満にはしない）",
    "POPULATION_ECONOMY §6 の重み（20/20/20/25/15）で総合満足度を整数計算する",
    "アクセス・サービス・公園・汚染から地価（0〜100）を計算する"
  ],
  "エラー": { "IllegalArgumentException": "負の加算量・減衰量、または 0〜100 外の入力スコア" }
}
*/
final class CityEnvironment {
    private val pollution = HashMap<Pair<BuildingId, PollutionKind>, Long>()

    /*
    {
      "責務": { "addPollution": "建物の指定種別の汚染を加算する" },
      "引数": {
        "building": "対象の建物ID",
        "kind": "汚染の種類",
        "amount": "加算量（0以上）"
      }
    }
    */
    fun addPollution(building: BuildingId, kind: PollutionKind, amount: Long) {
        require(amount >= 0L) { "汚染の加算量は 0 以上である必要があります: $amount" }
        val key = building to kind
        pollution[key] = (pollution[key] ?: 0L) + amount
    }

    /*
    {
      "責務": { "decayAll": "すべての記録済み汚染量を指定量だけ自然減衰させる（下限0）" },
      "引数": { "amount": "減衰量（0以上）" }
    }
    */
    fun decayAll(amount: Long) {
        require(amount >= 0L) { "汚染の減衰量は 0 以上である必要があります: $amount" }
        val iterator = pollution.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val next = entry.value - amount
            if (next <= 0L) iterator.remove() else entry.setValue(next)
        }
    }

    /*
    {
      "責務": { "pollutionOf": "建物の指定種別の汚染量を返す" },
      "引数": { "building": "建物ID", "kind": "汚染の種類" },
      "戻り値": { "Long": "現在の汚染量（未記録なら0）" }
    }
    */
    fun pollutionOf(building: BuildingId, kind: PollutionKind): Long = pollution[building to kind] ?: 0L

    /*
    {
      "責務": { "totalPollution": "指定建物の全種別の汚染合計を返す" },
      "引数": { "building": "建物ID" },
      "戻り値": { "Long": "汚染合計" }
    }
    */
    fun totalPollution(building: BuildingId): Long = PollutionKind.entries.sumOf { pollutionOf(building, it) }

    /*
    {
      "責務": { "evaluateHappiness": "POPULATION_ECONOMY §6 の構成比で満足度を算出する" },
      "引数": {
        "housing": "住宅・負担余裕（0〜100）",
        "jobs": "雇用・所得（0〜100）",
        "commute": "通勤アクセス（0〜100）",
        "services": "公共サービス（0〜100）",
        "environment": "環境・安全（0〜100）"
      },
      "戻り値": { "HappinessBreakdown": "各要素と総合満足度" }
    }
    */
    fun evaluateHappiness(
        housing: Int,
        jobs: Int,
        commute: Int,
        services: Int,
        environment: Int,
    ): HappinessBreakdown {
        checkScore(housing, "housing")
        checkScore(jobs, "jobs")
        checkScore(commute, "commute")
        checkScore(services, "services")
        checkScore(environment, "environment")
        val weighted = housing * 20 + jobs * 20 + commute * 20 + services * 25 + environment * 15
        return HappinessBreakdown(housing, jobs, commute, services, environment, weighted / 100)
    }

    /*
    {
      "責務": { "evaluateLandValue": "アクセス・公共サービス・公園効果と汚染から地価（0〜100）を計算する" },
      "引数": {
        "access": "交通アクセス評価（0〜100）",
        "services": "公共サービス評価（0〜100）",
        "parkBonus": "公園・魅力の加算（0以上）",
        "pollutionPenalty": "汚染による減算（0以上）"
      },
      "戻り値": { "Int": "0〜100 に収めた地価スコア" }
    }
    */
    fun evaluateLandValue(
        access: Int,
        services: Int,
        parkBonus: Int,
        pollutionPenalty: Int,
    ): Int {
        checkScore(access, "access")
        checkScore(services, "services")
        require(parkBonus >= 0) { "parkBonus は 0 以上である必要があります: $parkBonus" }
        require(pollutionPenalty >= 0) { "pollutionPenalty は 0 以上である必要があります: $pollutionPenalty" }
        val base = (access + services) / 2
        return (base + parkBonus - pollutionPenalty).coerceIn(0, 100)
    }

    /*
    {
      "責務": { "checkScore": "スコアが 0〜100 の範囲内であることを検証する" }
    }
    */
    private fun checkScore(value: Int, name: String) {
        require(value in 0..100) { "$name は 0〜100 の範囲である必要があります: $value" }
    }
}
