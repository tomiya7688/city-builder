package com.tomiya.citybuilder.process

/*
{
  "責務": { "MoveState": "個体が区間上にいるか、境界で進入を待っているかを表す移動State" },
  "処理": ["区間上の移動中か、境界での待機中かを区別する"],
  "補足": [
    "ON_SEGMENT: 所有区間の上で移動中。境界に入る前は容量を占有しない",
    "WAITING_AT_BOUNDARY: 境界の手前で進入判定の結果を待つ。容量はまだ占有しない"
  ]
}
*/
enum class MoveState {
    ON_SEGMENT,
    WAITING_AT_BOUNDARY,
}
