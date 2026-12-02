package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.CityView
import com.tomiya.citybuilder.shared.EntityId
import com.tomiya.citybuilder.shared.ViewInterest

/*
{
  "責務": { "CityViewProjector": "正規状態を読み取り、表示範囲の情報つきのCityViewを作る（状態は変更しない）" },
  "フィールド": {},
  "処理": [
    "全IDを読み取る",
    "各IDの区間が表示範囲に含まれるか判定する",
    "表示IDと全体数をまとめてCityViewにする"
  ],
  "副作用": {},
  "補足": ["表示範囲の変更で正規状態・論理時刻は変わらない", "表示範囲の外のIDも全体数に含める"]
}
*/
final class CityViewProjector {

    /*
    {
      "責務": { "project": "表示範囲に応じた投影を作る。正規状態は変えない" },
      "処理": [
        "正規状態の全IDを数える",
        "移動条件の区間が表示範囲に含まれるIDを表示集合へ入れる",
        "論理時刻と合わせてCityViewを返す"
      ],
      "引数": {
        "registry": "正規状態を持つ集団登録（読み取りのみ）",
        "tick": "投影の基になる論理時刻",
        "interest": "表示範囲の区間集合"
      },
      "戻り値": { "view": "読み取り専用の投影" },
      "副作用": {}
    }
    */
    fun project(registry: GroupRegistry, tick: Long, interest: ViewInterest): CityView {
        val visible = HashSet<EntityId>()
        val ids = registry.allIds()
        // 表示範囲の判定は読み取りだけで行い、登録は変更しない
        ids.forEach { id ->
            val key = registry.keyOf(id) ?: return@forEach
            if (key.segmentId in interest.copiedSegments) visible.add(id)
        }
        return CityView(snapshotTick = tick, visibleIds = visible, totalCount = ids.size)
    }
}
