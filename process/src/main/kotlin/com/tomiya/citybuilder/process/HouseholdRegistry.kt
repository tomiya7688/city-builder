package com.tomiya.citybuilder.process

/*
{
  "責務": { "HouseholdRegistry": "世帯と、住民が属する世帯を保持する（一人は一つの世帯に属する）" },
  "フィールド": {
    "members": "世帯ID → 住民の集合（非公開）",
    "householdOf": "住民ID → 世帯ID（非公開）"
  },
  "処理": ["世帯を作る", "住民を世帯に加える", "住民を世帯から外す", "退去した住民を外し、空の世帯を消す", "住民の所属を返す"],
  "副作用": { "members": "世帯の構成を変える", "householdOf": "所属を変える" },
  "エラー": {
    "IllegalArgumentException": "同じ世帯IDの再作成、既に別の世帯に属する住民、所属しない住民の退出"
  },
  "補足": ["世帯が住む建物は BuildingLifecycle が決める。ここは構成だけを持つ", "世帯の人数の上限は後の段階"]
}
*/
final class HouseholdRegistry {
    // 世帯 → 住民
    private val members = HashMap<HouseholdId, HashSet<CitizenId>>()
    // 住民 → 世帯
    private val householdOf = HashMap<CitizenId, HouseholdId>()

    /*
    {
      "責務": { "create": "空の世帯を作る" },
      "処理": ["同じIDの世帯が無いか確かめる", "空の世帯を登録する"],
      "引数": { "household": "世帯ID" },
      "副作用": { "members": "世帯を追加する" },
      "エラー": { "IllegalArgumentException": "同じIDの世帯が既にある" }
    }
    */
    fun create(household: HouseholdId) {
        require(household !in members) { "世帯が既にあります: ${household.raw}" }
        members[household] = HashSet()
    }

    /*
    {
      "責務": { "addMember": "住民を世帯に加える" },
      "処理": ["世帯があるか確かめる", "住民が他の世帯に属していないか確かめる", "加える"],
      "引数": { "household": "世帯ID", "citizen": "住民ID" },
      "副作用": { "members": "住民を加える", "householdOf": "所属を記録する" },
      "エラー": { "IllegalArgumentException": "世帯が無い、または住民が既に別の世帯にいる" }
    }
    */
    fun addMember(household: HouseholdId, citizen: CitizenId) {
        val set = members[household] ?: throw IllegalArgumentException("世帯がありません: ${household.raw}")
        require(householdOf[citizen] == null) { "住民は既に別の世帯にいます: ${citizen.raw}" }
        set.add(citizen)
        householdOf[citizen] = household
    }

    /*
    {
      "責務": { "removeMember": "住民を世帯から外す" },
      "処理": ["その世帯の住民か確かめる", "外す"],
      "引数": { "household": "世帯ID", "citizen": "住民ID" },
      "副作用": { "members": "住民を外す", "householdOf": "所属を消す" },
      "エラー": { "IllegalArgumentException": "その世帯の住民でない" }
    }
    */
    fun removeMember(household: HouseholdId, citizen: CitizenId) {
        require(householdOf[citizen] == household) { "その世帯の住民ではありません: ${citizen.raw}" }
        members.getValue(household).remove(citizen)
        householdOf.remove(citizen)
    }

    /*
    {
      "責務": { "removeCitizen": "住民を所属する世帯から外し、空になった世帯を消す" },
      "処理": ["住民の所属を引く（無ければ何もしない）", "世帯の住民から外す", "住民がいなくなった世帯を消す"],
      "引数": { "citizen": "住民ID" },
      "副作用": { "members": "住民を外し、空の世帯を消す", "householdOf": "所属を消す" },
      "補足": ["住民が退去した時に呼ぶ。所属の無い住民（世帯の登録が無い住宅の住民）は何もしない"]
    }
    */
    fun removeCitizen(citizen: CitizenId) {
        // 所属の無い住民は、世帯の登録に無いので何もしない
        val household = householdOf.remove(citizen) ?: return
        val set = members.getValue(household)
        set.remove(citizen)
        // 最後の住民が去った世帯は、世帯の数に数えないよう消す
        if (set.isEmpty()) members.remove(household)
    }

    /*
    {
      "責務": { "membersOf": "世帯の住民の写しを返す" },
      "処理": ["世帯の住民を複製して返す（無ければ空）"],
      "引数": { "household": "世帯ID" },
      "戻り値": { "citizens": "住民の集合" }
    }
    */
    fun membersOf(household: HouseholdId): Set<CitizenId> = members[household]?.toSet() ?: emptySet()

    /*
    {
      "責務": { "householdOf": "住民の所属する世帯を返す" },
      "処理": ["住民から世帯を引く"],
      "引数": { "citizen": "住民ID" },
      "戻り値": { "household": "世帯ID。所属しなければnull" }
    }
    */
    fun householdOf(citizen: CitizenId): HouseholdId? = householdOf[citizen]

    /*
    {
      "責務": { "exportHouseholds": "世帯と住民の写しを返す（保存用）" },
      "処理": ["世帯の表を複製して返す"],
      "戻り値": { "households": "世帯ID → 住民の集合" }
    }
    */
    fun exportHouseholds(): Map<HouseholdId, Set<CitizenId>> = members.mapValues { it.value.toSet() }

    /*
    {
      "責務": { "restoreHouseholds": "保存された世帯を、空の登録へ戻す（一人一世帯を検査する）" },
      "処理": ["登録が空であることを確かめる", "世帯を作り、住民を加える"],
      "引数": { "households": "世帯ID → 住民の集合" },
      "副作用": { "members": "世帯を登録する", "householdOf": "所属を登録する" },
      "エラー": { "IllegalArgumentException": "登録が空でない、または住民が二つの世帯にいる" }
    }
    */
    fun restoreHouseholds(households: Map<HouseholdId, Set<CitizenId>>) {
        require(members.isEmpty() && householdOf.isEmpty()) { "世帯の登録が空ではありません" }
        for ((household, citizens) in households) {
            create(household)
            citizens.forEach { addMember(household, it) }
        }
    }
}
