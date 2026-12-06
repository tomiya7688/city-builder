package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId

/*
{
  "責務": { "EntityPlacement": "個体の現在の所有区間・移動State・版を、判定に渡す読み取り専用の値として表す" },
  "フィールド": {
    "segment": "現在占有している区間",
    "state": "現在の移動State",
    "revision": "個体の状態の版。要求の期待版と一致しないと古い要求と判断する"
  },
  "処理": ["値を保持する"],
  "補足": ["判定はこの値の写しを使い、個体の正規状態は変更しない", "EntityIdは別に持つ"]
}
*/
final data class EntityPlacement(
    val segment: SegmentId,
    val state: MoveState,
    val revision: Long,
)
