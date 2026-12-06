package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId

/*
{
  "責務": { "EntityStateStore": "各IDの正規の移動条件（GroupKey）を唯一の正として保持する" },
  "フィールド": { "keyByEntity": "IDから現在の移動条件への対応（非公開）" },
  "処理": ["IDを新規登録する", "登録済みIDを取り除く", "移動条件を差し替える", "現在の全IDの写しを返す"],
  "副作用": { "keyByEntity": "登録・削除・差し替えで変更する" },
  "エラー": {
    "IllegalArgumentException": "登録済みIDの再登録、未登録IDの参照・削除・差し替え"
  },
  "補足": ["外部へは可変のマップを公開しない", "集団索引はこのストアから再構築できる"]
}
*/
final class EntityStateStore {
    // IDごとの正規の移動条件。外部から直接触らせない
    private val keyByEntity = HashMap<Long, GroupKey>()

    /*
    {
      "責務": { "add": "未登録のIDを移動条件つきで登録する" },
      "処理": ["重複登録でないか検査する", "移動条件を保存する"],
      "引数": { "id": "登録するID", "key": "初期の移動条件" },
      "副作用": { "keyByEntity": "IDを追加する" },
      "エラー": { "IllegalArgumentException": "idが既に登録されている" }
    }
    */
    fun add(id: EntityId, key: GroupKey) {
        // 二重登録は所有区間の二重化につながるため拒否する
        require(!keyByEntity.containsKey(id.raw)) { "既に登録済みのIDです: ${id.raw}" }
        keyByEntity[id.raw] = key
    }

    /*
    {
      "責務": { "remove": "登録済みIDを取り除き、直前の移動条件を返す" },
      "処理": ["登録の有無を検査する", "IDを取り除く"],
      "引数": { "id": "取り除くID" },
      "戻り値": { "key": "取り除く直前の移動条件" },
      "副作用": { "keyByEntity": "IDを削除する" },
      "エラー": { "IllegalArgumentException": "idが登録されていない" }
    }
    */
    fun remove(id: EntityId): GroupKey {
        // 未登録のIDは存在しない個体の削除なので拒否する
        return keyByEntity.remove(id.raw) ?: throw IllegalArgumentException("未登録のIDです: ${id.raw}")
    }

    /*
    {
      "責務": { "keyOf": "IDの現在の移動条件を返す（未登録ならnull）" },
      "処理": ["IDから移動条件を引く"],
      "引数": { "id": "問い合わせるID" },
      "戻り値": { "key": "現在の移動条件。未登録ならnull" }
    }
    */
    fun keyOf(id: EntityId): GroupKey? = keyByEntity[id.raw]

    /*
    {
      "責務": { "replace": "登録済みIDの移動条件を差し替え、直前の値を返す" },
      "処理": ["登録の有無を検査する", "新しい移動条件で上書きする"],
      "引数": { "id": "対象ID", "key": "新しい移動条件" },
      "戻り値": { "previous": "差し替え前の移動条件" },
      "副作用": { "keyByEntity": "対象IDの移動条件を更新する" },
      "エラー": { "IllegalArgumentException": "idが登録されていない" }
    }
    */
    fun replace(id: EntityId, key: GroupKey): GroupKey {
        // 未登録IDへの差し替えは新規登録と混同されるため拒否する
        val previous = keyByEntity[id.raw] ?: throw IllegalArgumentException("未登録のIDです: ${id.raw}")
        keyByEntity[id.raw] = key
        return previous
    }

    /*
    {
      "責務": { "allIds": "現在登録されている全IDの写しを返す" },
      "処理": ["キーの集合を複製する", "EntityIdへ変換して返す"],
      "戻り値": { "ids": "登録中のIDの集合（呼び出し側が変更しても内部へ影響しない）" }
    }
    */
    fun allIds(): Set<EntityId> = keyByEntity.keys.mapTo(HashSet()) { EntityId(it) }

    /*
    {
      "責務": { "size": "登録中のIDの数を返す" },
      "処理": ["マップの件数を返す"],
      "戻り値": { "size": "登録中のID数" }
    }
    */
    fun size(): Int = keyByEntity.size
}
