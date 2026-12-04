package com.tomiya.citybuilder.process

/*
{
  "責務": { "CapacityLedger": "区間の滞在容量と競合領域の占有を、確定時にまとめて更新する台帳" },
  "フィールド": {
    "graph": "容量を引く対象の区間を持つ交通グラフ（参照のみ）",
    "occupancy": "区間ごとの現在の占有数（非公開）",
    "zoneHolders": "競合領域ごとの占有者数（非公開）"
  },
  "処理": [
    "進入先の空き数と競合領域の占有を問い合わせる",
    "指定数の進入を、容量と競合の検査後に一括で確定する",
    "退出時に占有を解放する"
  ],
  "副作用": { "occupancy": "進入・退出で変化する", "zoneHolders": "進入・退出で変化する" },
  "エラー": {
    "IllegalArgumentException": "未知の区間、容量超過、占有されている競合領域への進入、解放数の超過"
  },
  "補足": ["単一スレッドで確定する前提。検査を全て終えてから書き換えるので途中失敗が無い"]
}
*/
final class CapacityLedger(private val graph: TrafficGraph) {
    // 区間ごとの現在の占有数
    private val occupancy = HashMap<SegmentId, Int>()
    // 区間と競合領域の組ごとの占有数（退出は進入と同じ組でなければ拒否する）
    private val occupancyByZone = HashMap<Pair<SegmentId, ConflictZoneId?>, Int>()
    // 競合領域ごとの占有者数
    private val zoneHolders = HashMap<ConflictZoneId, Int>()

    /*
    {
      "責務": { "freeSlots": "区間に新たに入れる残りの数を返す" },
      "処理": ["区間の容量から現在の占有数を引く"],
      "引数": { "segment": "対象の区間" },
      "戻り値": { "free": "残りの数（0以上）" },
      "エラー": { "IllegalArgumentException": "区間がグラフに存在しない" }
    }
    */
    fun freeSlots(segment: SegmentId): Int {
        val capacity = graph.segment(segment)?.capacity ?: throw IllegalArgumentException("未知の区間です: ${segment.raw}")
        return capacity - (occupancy[segment] ?: 0)
    }

    /*
    {
      "責務": { "isZoneFree": "競合領域が他の通行者に占有されていないか返す" },
      "処理": ["領域が無ければ空きとする", "占有者数が0か確認する"],
      "引数": { "zone": "競合領域（無ければnull）" },
      "戻り値": { "free": "進入可能ならtrue" }
    }
    */
    fun isZoneFree(zone: ConflictZoneId?): Boolean = zone == null || (zoneHolders[zone] ?: 0) == 0

    /*
    {
      "責務": { "admit": "境界から指定数を進入させ、容量と占有を一括で更新する" },
      "処理": [
        "進入先の空きが足りるか検査する",
        "競合領域が空いているか検査する",
        "進入先の占有数と競合領域の占有者数を増やす"
      ],
      "引数": { "boundary": "進入する境界", "count": "進入させる数（1以上）" },
      "副作用": { "occupancy": "進入先の占有数を増やす", "zoneHolders": "競合領域の占有者数を増やす" },
      "エラー": { "IllegalArgumentException": "空きの不足、競合領域が占有中、countが1未満" }
    }
    */
    fun admit(boundary: Boundary, count: Int) {
        require(count >= 1) { "進入数は 1 以上である必要があります: $count" }
        // 検査を全て終えてから更新する（途中で失敗しても何も変わらない）
        require(freeSlots(boundary.to) >= count) { "進入先の空きが足りません: ${boundary.to.raw}" }
        require(isZoneFree(boundary.conflictZone)) { "競合領域が占有中です" }
        val key = boundary.to to boundary.conflictZone
        occupancy[boundary.to] = (occupancy[boundary.to] ?: 0) + count
        occupancyByZone[key] = (occupancyByZone[key] ?: 0) + count
        boundary.conflictZone?.let { zone -> zoneHolders[zone] = (zoneHolders[zone] ?: 0) + count }
    }

    /*
    {
      "責務": { "leave": "区間から退出する数だけ占有を解放する" },
      "処理": ["進入時と同じ区間・競合領域の組で占有数が足りるか検査する", "占有数と競合領域の占有者数を減らす"],
      "引数": {
        "segment": "退出する区間",
        "zone": "退出に伴い解放する競合領域（無ければnull）",
        "count": "退出させる数（1以上）"
      },
      "副作用": { "occupancy": "占有数を減らす", "zoneHolders": "競合領域の占有者数を減らす" },
      "エラー": { "IllegalArgumentException": "同じ組での占有数を超える解放（進入時と違う競合領域を指定した場合を含む）" }
    }
    */
    fun leave(segment: SegmentId, zone: ConflictZoneId?, count: Int) {
        require(count >= 1) { "退出数は 1 以上である必要があります: $count" }
        // 進入したときと同じ区間・競合領域の組でなければ解放できない（別の組から外すと占有が食い違う）
        val key = segment to zone
        val current = occupancyByZone[key] ?: 0
        require(current >= count) { "その区間・競合領域での占有数を超える退出です: $current < $count" }
        occupancyByZone[key] = current - count
        occupancy[segment] = (occupancy[segment] ?: 0) - count
        zone?.let { zoneHolders[it] = (zoneHolders[it] ?: 0) - count }
    }
}
