package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId

/*
{
  "責務": { "GroupMembership": "移動条件ごとの集団（派生索引）と、IDの所属を管理する" },
  "フィールド": {
    "groupByKey": "移動条件から集団IDへの対応（非公開）",
    "keyByGroup": "集団IDから移動条件への対応（非公開）",
    "membersByGroup": "集団IDごとの所属ID集合（非公開）",
    "groupByEntity": "IDから所属集団IDへの対応（非公開）",
    "nextGroupRaw": "次に採番する集団番号"
  },
  "処理": ["移動条件に対応する集団を用意する", "IDを集団へ加える", "IDを集団から外す", "空になった集団を消す"],
  "副作用": { "各索引": "加入・離脱で変更する" },
  "エラー": {
    "IllegalArgumentException": "既に所属しているIDの再加入、所属していないIDの離脱"
  },
  "補足": ["正規の状態はEntityStateStoreが持ち、ここは派生索引", "直接呼ぶと正規状態と食い違うため、通常はGroupRegistryから使う"]
}
*/
final class GroupMembership {
    // 移動条件から集団IDを引く索引
    private val groupByKey = HashMap<GroupKey, GroupId>()
    // 集団IDから移動条件を引く索引
    private val keyByGroup = HashMap<GroupId, GroupKey>()
    // 集団ごとの所属ID。外部には複製を返す
    private val membersByGroup = HashMap<GroupId, HashSet<Long>>()
    // IDから所属集団を引く索引（所属は常に一つ）
    private val groupByEntity = HashMap<Long, GroupId>()
    // 次に採番する集団番号
    private var nextGroupRaw: Long = 1L

    /*
    {
      "責務": { "join": "IDを移動条件に対応する集団へ加える" },
      "処理": ["既所属でないか検査する", "移動条件の集団を取得または作成する", "IDを所属集団へ加える"],
      "引数": { "id": "加入させるID", "key": "加入先の移動条件" },
      "副作用": { "各索引": "集団の作成と所属の追加を行う" },
      "エラー": { "IllegalArgumentException": "idが既に別の集団に所属している" }
    }
    */
    fun join(id: EntityId, key: GroupKey) {
        // 一つのIDが同時に複数の集団へ属すると二重計算になるため拒否する
        require(!groupByEntity.containsKey(id.raw)) { "既に所属済みのIDです: ${id.raw}" }
        val group = groupFor(key)
        membersByGroup.getValue(group).add(id.raw)
        groupByEntity[id.raw] = group
    }

    /*
    {
      "責務": { "leave": "IDを所属集団から外す" },
      "処理": ["所属を検査する", "集団からIDを除く", "空になった集団を索引から消す"],
      "引数": { "id": "離脱させるID" },
      "副作用": { "各索引": "所属を除き、空の集団を消す" },
      "エラー": { "IllegalArgumentException": "idがどの集団にも所属していない" }
    }
    */
    fun leave(id: EntityId) {
        // 所属していないIDを外すと索引の不整合になるため拒否する
        val group = groupByEntity.remove(id.raw) ?: throw IllegalArgumentException("所属していないIDです: ${id.raw}")
        val members = membersByGroup.getValue(group)
        members.remove(id.raw)
        // 空の集団は派生索引として残す必要がないため消す
        if (members.isEmpty()) {
            membersByGroup.remove(group)
            // 集団IDに対応する移動条件を取り出し、移動条件側の索引も消す
            keyByGroup.remove(group)?.let { groupByKey.remove(it) }
        }
    }

    /*
    {
      "責務": { "membersOf": "指定集団の所属IDの写しを返す" },
      "処理": ["集団の所属を取得する", "複製して返す"],
      "引数": { "group": "対象の集団ID" },
      "戻り値": { "ids": "所属IDの集合。集団が無ければ空" }
    }
    */
    fun membersOf(group: GroupId): Set<EntityId> =
        membersByGroup[group]?.mapTo(HashSet()) { EntityId(it) } ?: emptySet()

    /*
    {
      "責務": { "groupOf": "IDの所属集団を返す（無所属ならnull）" },
      "処理": ["IDから所属集団を引く"],
      "引数": { "id": "問い合わせるID" },
      "戻り値": { "group": "所属集団ID。無所属ならnull" }
    }
    */
    fun groupOf(id: EntityId): GroupId? = groupByEntity[id.raw]

    /*
    {
      "責務": { "keyOf": "集団の移動条件を返す（無ければnull）" },
      "処理": ["集団IDから移動条件を引く"],
      "引数": { "group": "対象の集団ID" },
      "戻り値": { "key": "移動条件。無ければnull" }
    }
    */
    fun keyOf(group: GroupId): GroupKey? = keyByGroup[group]

    /*
    {
      "責務": { "allIds": "どの集団にも所属しているIDの写しを返す" },
      "処理": ["所属索引のキーを複製する"],
      "戻り値": { "ids": "所属中の全ID" }
    }
    */
    fun allIds(): Set<EntityId> = groupByEntity.keys.mapTo(HashSet()) { EntityId(it) }

    /*
    {
      "責務": { "groupFor": "移動条件に対応する集団を返し、無ければ作る" },
      "処理": ["既存の集団があれば返す", "無ければ新しい番号で作成する"],
      "引数": { "key": "移動条件" },
      "戻り値": { "group": "移動条件に対応する集団ID" },
      "副作用": { "各索引": "新規集団の場合に登録する" }
    }
    */
    private fun groupFor(key: GroupKey): GroupId {
        // 既に同じ移動条件の集団があればそれを使う
        groupByKey[key]?.let { return it }
        // 新規の集団を採番して三つの索引へ登録する
        val group = GroupId(nextGroupRaw++)
        groupByKey[key] = group
        keyByGroup[group] = key
        membersByGroup[group] = HashSet()
        return group
    }
}
