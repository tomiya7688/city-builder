package com.tomiya.citybuilder.process

/*
{
  "責務": { "WaitReason": "進入できず待機させる理由を表す" },
  "処理": ["待機の種類を区別する"],
  "補足": [
    "SIGNAL_RED: 信号が進入を許さない",
    "CAPACITY_FULL: 入場容量や滞在容量の空きが足りない",
    "CONFLICT_ZONE_BUSY: 競合領域が他の通行者に占有されている",
    "QUEUE_BEHIND: 待機列の先頭ではないため、列の後ろで待つ"
  ]
}
*/
enum class WaitReason {
    SIGNAL_RED,
    CAPACITY_FULL,
    CONFLICT_ZONE_BUSY,
    // 待機列の先頭ではないため、列の後ろで待つ
    QUEUE_BEHIND,
}
