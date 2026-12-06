package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId

/*
{
  "責務": { "TrafficState": "交通の世界の状態を、保存と復元のために一つの値にまとめる" },
  "フィールド": {
    "placements": "個体ID → 所属",
    "occupancy": "（区間, 競合領域）→ 占有数（競合領域が無ければnull）",
    "flows": "競合領域 → 進入した境界",
    "waiters": "待機列の行（列の順）",
    "entered": "個体ID → 今の区間に入った時の競合領域（無ければnull）"
  }
}
*/
final data class TrafficState(
    val placements: Map<EntityId, EntityPlacement>,
    val occupancy: Map<Pair<SegmentId, ConflictZoneId?>, Int>,
    val flows: Map<ConflictZoneId, BoundaryId>,
    val waiters: List<WaitingLedger.WaitingEntry>,
    val entered: Map<EntityId, ConflictZoneId?>,
)
