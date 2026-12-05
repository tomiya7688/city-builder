package com.tomiya.citybuilder.process

/*
{
  "責務": { "CapacityLedger": "区間の滞在容量と、競合領域の占有を、確定時にまとめて更新する台帳" },
  "フィールド": {
    "graph": "容量を引く対象の区間を持つ交通グラフ（参照のみ）",
    "occupancy": "区間ごとの現在の占有数（非公開）",
    "occupancyByZone": "区間と競合領域の組ごとの占有数（非公開。退出は進入と同じ組でなければ拒否）",
    "zoneHolders": "競合領域ごとの占有者数（非公開）",
    "zoneFlow": "競合領域を占有している流れ（進入した境界）。同じ流れは同じ領域を共有できる（非公開）"
  },
  "処理": [
    "区間の空き数を問い合わせる",
    "競合領域を、その流れが使えるかを問い合わせる",
    "指定数の進入を、容量と競合の検査後に一括で確定する",
    "進入と同じ区間・競合領域の組でだけ退出を確定する"
  ],
  "副作用": { "occupancy": "進入・退出で変化する", "zoneHolders": "進入・退出で変化する", "zoneFlow": "占有者が0になると消える" },
  "エラー": {
    "IllegalArgumentException": "進入先の空きが足りない、競合領域を別の流れが占有中、進入数が1未満、同じ組での占有数を超える退出"
  },
  "補足": [
    "同じ流れ（同じ境界から入る人）は、同じ競合領域に同時に入れる（TRAFFIC_VERTICAL_SLICE §4 の同時2人まで）",
    "別の流れ（例: 歩行者と右折車）は、占有が消えるまで待つ",
    "単一スレッドで確定する前提。検査を全て終えてから書き換える"
  ]
}
*/
final class CapacityLedger(private val graph: TrafficGraph) {
    // 区間ごとの現在の占有数
    private val occupancy = HashMap<SegmentId, Int>()
    // 区間と競合領域の組ごとの占有数
    private val occupancyByZone = HashMap<Pair<SegmentId, ConflictZoneId?>, Int>()
    // 競合領域ごとの占有者数
    private val zoneHolders = HashMap<ConflictZoneId, Int>()
    // 競合領域を占有している流れ（進入した境界）
    private val zoneFlow = HashMap<ConflictZoneId, BoundaryId>()

    /*
    {
      "責務": { "exportOccupancy": "区間と競合領域の組ごとの占有数の写しを返す（保存用）" },
      "処理": ["占有の表を複製して返す"],
      "戻り値": { "occupancy": "（区間, 競合領域）→ 占有数" }
    }
    */
    fun exportOccupancy(): Map<Pair<SegmentId, ConflictZoneId?>, Int> = occupancyByZone.toMap()

    /*
    {
      "責務": { "exportZoneFlows": "競合領域を占有している流れの写しを返す（保存用）" },
      "処理": ["流れの表を複製して返す"],
      "戻り値": { "flows": "競合領域 → 進入した境界" }
    }
    */
    fun exportZoneFlows(): Map<ConflictZoneId, BoundaryId> = zoneFlow.toMap()

    /*
    {
      "責務": { "restoreState": "保存された占有と流れを、空の台帳へ戻す（容量と流れの整合を検査する）" },
      "処理": [
        "台帳が空であることを確かめる",
        "占有数が1以上で、区間が存在し、容量を超えないことを確かめる",
        "占有のある競合領域には流れがあることを確かめる",
        "占有と流れを登録する"
      ],
      "引数": {
        "occupancy": "（区間, 競合領域）→ 占有数",
        "flows": "競合領域 → 進入した境界"
      },
      "副作用": { "occupancy": "占有を登録する", "zoneHolders": "競合領域の占有者数を登録する", "zoneFlow": "流れを登録する" },
      "エラー": { "IllegalArgumentException": "占有数が不正、容量超過、流れの欠落、台帳が空でない" }
    }
    */
    fun restoreState(occupancyByKey: Map<Pair<SegmentId, ConflictZoneId?>, Int>, flows: Map<ConflictZoneId, BoundaryId>) {
        require(occupancy.isEmpty() && occupancyByZone.isEmpty() && zoneHolders.isEmpty() && zoneFlow.isEmpty()) { "台帳が空ではありません" }
        require(occupancyByKey.keys.toSet().size == occupancyByKey.size) { "占有の組が重複しています" }
        for ((key, count) in occupancyByKey) {
            require(count >= 1) { "占有数は 1 以上である必要があります: $count" }
            val segment = graph.segment(key.first)?.id ?: throw IllegalArgumentException("未知の区間です: ${key.first.raw}")
            occupancyByZone[key] = count
            occupancy[segment] = (occupancy[segment] ?: 0) + count
            key.second?.let { zone -> zoneHolders[zone] = (zoneHolders[zone] ?: 0) + count }
        }
        for ((segment, total) in occupancy) {
            require(total <= (graph.segment(segment)?.capacity ?: 0)) { "占有が容量を超えています: ${segment.raw}" }
        }
        for ((zone, holders) in zoneHolders) {
            require(holders == 0 || zone in flows) { "占有のある競合領域に流れがありません: ${zone.raw}" }
        }
        zoneFlow.putAll(flows)
    }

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
      "責務": { "isZoneOpenFor": "境界から入る流れが、競合領域を使えるかを返す" },
      "処理": ["競合領域が無ければ使える", "占有者が無ければ使える", "占有している流れが同じ境界なら使える"],
      "引数": { "boundary": "進入しようとする境界" },
      "戻り値": { "open": "使えるならtrue" }
    }
    */
    fun isZoneOpenFor(boundary: Boundary): Boolean {
        val zone = boundary.conflictZone ?: return true
        if ((zoneHolders[zone] ?: 0) == 0) return true
        return zoneFlow[zone] == boundary.id
    }

    /*
    {
      "責務": { "admit": "境界から指定数を進入させ、容量と占有を一括で更新する" },
      "処理": [
        "進入先の空きが足りるか検査する",
        "競合領域を別の流れが占有していないか検査する",
        "占有数・競合領域の占有者数・流れを更新する"
      ],
      "引数": { "boundary": "進入する境界", "count": "進入させる数（1以上）" },
      "副作用": { "occupancy": "進入先の占有数を増やす", "zoneHolders": "競合領域の占有者数を増やす", "zoneFlow": "流れを記録する" },
      "エラー": { "IllegalArgumentException": "空きの不足、別の流れが競合領域を占有中、countが1未満" }
    }
    */
    fun admit(boundary: Boundary, count: Int) {
        require(count >= 1) { "進入数は 1 以上である必要があります: $count" }
        require(freeSlots(boundary.to) >= count) { "進入先の空きが足りません: ${boundary.to.raw}" }
        require(isZoneOpenFor(boundary)) { "競合領域を別の流れが占有中です" }
        val key = boundary.to to boundary.conflictZone
        occupancy[boundary.to] = (occupancy[boundary.to] ?: 0) + count
        occupancyByZone[key] = (occupancyByZone[key] ?: 0) + count
        boundary.conflictZone?.let { zone ->
            zoneHolders[zone] = (zoneHolders[zone] ?: 0) + count
            zoneFlow[zone] = boundary.id
        }
    }

    /*
    {
      "責務": { "occupyWithoutZone": "競合領域を使わない占有を、初期配置などで計上する" },
      "処理": ["区間の空きが足りるか検査する", "区間の占有数を増やす（競合領域は使わない）"],
      "引数": { "segment": "占有する区間", "count": "占有する数（1以上）" },
      "副作用": { "occupancy": "区間の占有数を増やす" },
      "エラー": { "IllegalArgumentException": "空きの不足、countが1未満" }
    }
    */
    fun occupyWithoutZone(segment: SegmentId, count: Int) {
        require(count >= 1) { "占有数は 1 以上である必要があります: $count" }
        require(freeSlots(segment) >= count) { "占有の空きが足りません: ${segment.raw}" }
        occupancy[segment] = (occupancy[segment] ?: 0) + count
        val key = segment to null
        occupancyByZone[key] = (occupancyByZone[key] ?: 0) + count
    }

    /*
    {
      "責務": { "leave": "区間から退出する数だけ占有を解放する" },
      "処理": [
        "進入時と同じ区間・競合領域の組で占有数が足りるか検査する",
        "占有数と競合領域の占有者数を減らす",
        "競合領域の占有者が0になれば流れの記録を消す"
      ],
      "引数": {
        "segment": "退出する区間",
        "zone": "退出に伴い解放する競合領域（無ければnull）",
        "count": "退出させる数（1以上）"
      },
      "副作用": { "occupancy": "占有数を減らす", "zoneHolders": "競合領域の占有者数を減らす", "zoneFlow": "占有者が0なら消す" },
      "エラー": { "IllegalArgumentException": "同じ組での占有数を超える退出（進入時と違う競合領域を指定した場合を含む）" }
    }
    */
    fun leave(segment: SegmentId, zone: ConflictZoneId?, count: Int) {
        require(count >= 1) { "退出数は 1 以上である必要があります: $count" }
        val key = segment to zone
        val current = occupancyByZone[key] ?: 0
        require(current >= count) { "その区間・競合領域での占有数を超える退出です: $current < $count" }
        // 占有が0になった組は消す（保存に0件の組を残さないため）
        if (current == count) occupancyByZone.remove(key) else occupancyByZone[key] = current - count
        occupancy[segment] = (occupancy[segment] ?: 0) - count
        if (zone != null) {
            val holders = (zoneHolders[zone] ?: 0) - count
            zoneHolders[zone] = holders
            if (holders == 0) zoneFlow.remove(zone)
        }
    }
}
