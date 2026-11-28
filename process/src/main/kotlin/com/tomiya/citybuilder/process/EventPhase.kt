package com.tomiya.citybuilder.process

/*
{
  "責務": { "EventPhase": "同一時刻内でイベントを処理する順番（位相）を表す" },
  "フィールド": { "order": "位相の並び順の数値。小さいほど先に処理する" },
  "処理": ["位相の順序値を保持する"],
  "補足": [
    "INPUT: 外部コマンドや構造変更など、現在時刻の入力確定",
    "MOVE_COMPLETE: 移動完了・退出・施設利用完了・占有の解放",
    "CONDITION: 信号・インフラ・ポリシー等の条件変更と待機解除通知",
    "BOUNDARY: 境界への進入判定・State遷移・容量確保",
    "PROJECTION: 確定差分からの統計・通知・読み取り投影作成"
  ]
}
*/
enum class EventPhase(val order: Int) {
    INPUT(0),
    MOVE_COMPLETE(10),
    CONDITION(20),
    BOUNDARY(30),
    PROJECTION(40),
}
