package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId

/*
{
  "責務": { "GroupRegistry": "正規のIDStateと派生の集団索引を、一つの処理境界でだけ更新する窓口" },
  "フィールド": {
    "store": "IDごとの正規の移動条件（EntityStateStore）",
    "membership": "移動条件ごとの派生集団（GroupMembership）"
  },
  "処理": ["IDを登録する", "IDの集合を移動条件へ一括移管する（分割・統合を含む）", "両者の一致を検査する"],
  "副作用": { "store": "移管の確定で移動条件を書き換える", "membership": "所属を移管する" },
  "エラー": {
    "IllegalArgumentException": "未登録ID、重複したID指定。失敗時は何も変更しない"
  },
  "補足": ["索引だけを更新して正規状態を置き去りにしない", "UIや描画からは呼ばない"]
}
*/
final class GroupRegistry {
    // 正規の移動条件
    private val store = EntityStateStore()
    // 派生の集団索引
    private val membership = GroupMembership()

    /*
    {
      "責務": { "register": "新しいIDを移動条件つきで登録し、集団へ加える" },
      "処理": ["正規状態へ登録する", "同じ移動条件の集団へ加える"],
      "引数": { "id": "登録するID", "key": "初期の移動条件" },
      "副作用": { "store": "IDを追加する", "membership": "集団へ加える" },
      "エラー": { "IllegalArgumentException": "idが既に登録されている" }
    }
    */
    fun register(id: EntityId, key: GroupKey) {
        // 正規状態への登録が先。失敗すれば索引には何も入らない
        store.add(id, key)
        membership.join(id, key)
    }

    /*
    {
      "責務": { "transfer": "複数IDを同じ移動条件へ一括で移す（分割・統合を含む）" },
      "処理": [
        "IDに重複が無いか検査する",
        "全IDが登録されているか検査する",
        "各IDを旧集団から外す",
        "正規の移動条件を差し替える",
        "新しい集団へ加える"
      ],
      "引数": { "ids": "移す対象のID集合", "to": "移動先の移動条件" },
      "戻り値": { "moved": "移したIDの数" },
      "副作用": { "store": "対象IDの移動条件を書き換える", "membership": "対象IDの所属を移す" },
      "エラー": {
        "IllegalArgumentException": "未登録のIDを含む、またはIDが重複している。失敗時は変更なし"
      },
      "補足": ["検査を全て終えてから書き換えるので途中失敗が無い", "同じ移動条件なら何もしない（移動数0）"]
    }
    */
    fun transfer(ids: Collection<EntityId>, to: GroupKey): Int {
        // 重複指定は同じIDを二度移すことになるため、確定前に拒否する
        val distinct = ids.toSet()
        require(distinct.size == ids.size) { "移管対象に重複したIDがあります" }
        // 未登録のIDが一つでもあれば全体を拒否する（部分的な移管を防ぐ）
        distinct.forEach { id ->
            require(store.keyOf(id) != null) { "未登録のIDを含みます: ${id.raw}" }
        }
        var moved = 0
        distinct.forEach { id ->
            val from = store.keyOf(id)
            // 検査済みのため null にはならない
            if (from == to) return@forEach
            membership.leave(id)
            store.replace(id, to)
            membership.join(id, to)
            moved++
        }
        return moved
    }

    /*
    {
      "責務": { "isConsistent": "正規状態と派生索引が一致しているか検査する" },
      "処理": [
        "所属しているIDの集合が登録IDの集合と等しいか確認する",
        "各IDの所属集団の移動条件が正規の移動条件と一致するか確認する"
      ],
      "戻り値": { "consistent": "一致していればtrue" }
    }
    */
    fun isConsistent(): Boolean {
        // 登録されているのに所属が無い、または所属だけがあるIDを検出する
        if (store.allIds() != membership.allIds()) return false
        // 各IDの所属集団の条件が正規の条件と食い違わないか確認する
        return store.allIds().all { id ->
            val group = membership.groupOf(id) ?: return@all false
            membership.keyOf(group) == store.keyOf(id)
        }
    }

    /*
    {
      "責務": { "membersOf": "移動条件に対応する集団の所属ID（検証・表示用の写し）を返す" },
      "処理": ["移動条件の集団を探す", "所属IDの写しを返す"],
      "引数": { "key": "移動条件" },
      "戻り値": { "ids": "その移動条件の所属ID。無ければ空" }
    }
    */
    fun membersOf(key: GroupKey): Set<EntityId> {
        // 一つのIDから所属集団を経由して探すため、全所属から条件で絞る
        return store.allIds().filter { store.keyOf(it) == key }.toSet()
    }

    /*
    {
      "責務": { "allIds": "登録中の全IDの写しを返す" },
      "処理": ["正規状態のIDを返す"],
      "戻り値": { "ids": "登録中のID集合" }
    }
    */
    fun allIds(): Set<EntityId> = store.allIds()

    /*
    {
      "責務": { "keyOf": "IDの現在の移動条件を返す" },
      "処理": ["正規状態から移動条件を引く"],
      "引数": { "id": "問い合わせるID" },
      "戻り値": { "key": "移動条件。未登録ならnull" }
    }
    */
    fun keyOf(id: EntityId): GroupKey? = store.keyOf(id)
}
