package com.tomiya.citybuilder.process

/*
{
  "責務": { "CityLayout": "地形の上に道路と敷地を配置し、配置できない理由を返す（Phase1の最初の段階）" },
  "フィールド": {
    "terrain": "地形（範囲と水域）。参照のみ",
    "roadCells": "道路のセルの集合（非公開）",
    "plotOwner": "セル → 敷地ID（非公開）",
    "plotRects": "敷地ID → 敷地の矩形（非公開）"
  },
  "処理": [
    "直線の道路を、水域・既存の道路・敷地と重ならない範囲で置く",
    "敷地の矩形を、範囲内・水域外・道路と重ならず、道路に接する場合だけ置く",
    "配置できない理由を文字列で返す（UIへ表示できるように）"
  ],
  "副作用": { "roadCells": "道路を追加する", "plotOwner": "敷地を追加する", "plotRects": "敷地を追加する" },
  "エラー": { "IllegalArgumentException": "道路が直線でない、配置できない理由がある、同じ敷地IDが既にある" },
  "補足": ["交差・橋・曲線は後の段階で扱う", "道路を置く・敷地を置くの両方が、失敗時に何も変えない"]
}
*/
final class CityLayout(private val terrain: TerrainGrid) {
    // 道路のセル（向きごと）。両方の向きが重なるセルは交差点になる
    private val horizontalRoads = HashSet<CellPos>()
    private val verticalRoads = HashSet<CellPos>()
    // 敷地が占めるセルと、その持ち主
    private val plotOwner = HashMap<CellPos, PlotId>()
    // 敷地ID → 矩形
    private val plotRects = HashMap<PlotId, PlotRect>()

    /*
    {
      "責務": { "placeRoad": "始点と終点を結ぶ直線の道路を置く" },
      "処理": [
        "始点と終点が同じ行か同じ列か検査する",
        "経路上の各セルに配置できない理由がないか検査する",
        "全セルを道路として登録する"
      ],
      "引数": { "from": "始点のセル", "to": "終点のセル" },
      "戻り値": { "cellCount": "置いた道路のセル数" },
      "副作用": { "roadCells": "経路上のセルを追加する" },
      "エラー": { "IllegalArgumentException": "斜め、または配置できないセルを含む（何も変えない）" }
    }
    */
    fun placeRoad(from: CellPos, to: CellPos): Int {
        require(from != to) { "道路は2点が異なる必要があります" }
        val horizontal = from.y == to.y
        val line = straightLine(from, to)
        // 一つでも置けないセルがあれば全体を拒否する（途中まで置かない）
        for (cell in line) {
            val reason = roadBlockerFor(cell, horizontal)
            require(reason == null) { "道路を置けません (${cell.x},${cell.y}): $reason" }
        }
        (if (horizontal) horizontalRoads else verticalRoads).addAll(line)
        return line.size
    }

    /*
    {
      "責務": { "roadBlockerFor": "セルに向きつきの道路を置けない理由を返す（置けるならnull）。直交する道路との交差は置ける" },
      "処理": [
        "範囲外・水域を調べる",
        "敷地と重なるか調べる",
        "同じ向きの道路と重なるか調べる（直交する道路との交差は許す）"
      ],
      "引数": { "cell": "調べるセル", "horizontal": "東西向きの道路か" },
      "戻り値": { "reason": "置けない理由。置けるならnull" }
    }
    */
    fun roadBlockerFor(cell: CellPos, horizontal: Boolean): String? {
        cellBlocker(cell)?.let { return it }
        if (cell in plotOwner) return "敷地と重なります"
        val sameOrientation = if (horizontal) horizontalRoads else verticalRoads
        if (cell in sameOrientation) return "同じ向きの道路と重なります"
        return null
    }

    /*
    {
      "責務": { "checkPlot": "敷地を置けない理由を返す（置けるならnull）" },
      "処理": [
        "敷地IDが未使用か調べる",
        "矩形の各セルを範囲・水域・道路・他の敷地と照合する",
        "道路に接しているか調べる"
      ],
      "引数": { "id": "敷地ID", "rect": "敷地の矩形" },
      "戻り値": { "reason": "置けない理由。置けるならnull" }
    }
    */
    fun checkPlot(id: PlotId, rect: PlotRect): String? {
        if (id in plotRects) return "同じ敷地IDが既にあります"
        for (cell in rect.cells()) {
            val reason = plotCellBlocker(cell)
            if (reason != null) return reason
        }
        // 道路に接していない土地は、接道できないため置けない
        if (!hasFrontage(rect)) return "道路に接していません（接道なし）。区画は道路に接する位置に置いてください"
        return null
    }

    /*
    {
      "責務": { "placePlot": "道路に接する敷地を置く" },
      "処理": ["checkPlot で置ける か調べる", "全セルを敷地として登録する"],
      "引数": { "id": "敷地ID", "rect": "敷地の矩形" },
      "副作用": { "plotOwner": "敷地のセルを追加する", "plotRects": "敷地を追加する" },
      "エラー": { "IllegalArgumentException": "checkPlot が理由を返す場合（何も変えない）" }
    }
    */
    fun placePlot(id: PlotId, rect: PlotRect) {
        val reason = checkPlot(id, rect)
        require(reason == null) { "敷地を置けません: $reason" }
        plotRects[id] = rect
        rect.cells().forEach { plotOwner[it] = id }
    }

    /*
    {
      "責務": { "hasPlot": "敷地IDが配置済みの敷地か返す" },
      "処理": ["敷地の矩形の表に含まれるか調べる"],
      "引数": { "id": "敷地ID" },
      "戻り値": { "exists": "配置済みならtrue" }
    }
    */
    /*
    {
      "責務": { "removeRoad": "直線上の道路を撤去する。敷地の接道が無くなる撤去はしない" },
      "処理": ["全セルに指定の向きの道路があるか検査する", "撤去後も全敷地が接道するか検査する", "道路を外す"],
      "引数": { "from": "始点のセル", "to": "終点のセル（始点と同じなら1セル）" },
      "戻り値": { "cellCount": "撤去したセル数" },
      "副作用": { "roadCells": "経路上のセルを外す" },
      "エラー": { "IllegalArgumentException": "斜め、道路がない、接道しなくなる敷地がある（何も変えない）" }
    }
    */
    fun removeRoad(from: CellPos, to: CellPos): Int {
        require(from.x == to.x || from.y == to.y) { "道路は直線でなければなりません（斜めは未対応）" }
        val line = straightLine(from, to)
        // 2点なら指定の向きだけ、1点ならそのセルの両方の向きを撤去する
        val single = from == to
        val removedHorizontal = if (single || from.y == to.y) line.toSet() else emptySet()
        val removedVertical = if (single || from.x == to.x) line.toSet() else emptySet()
        val covered = removedHorizontal.intersect(horizontalRoads) + removedVertical.intersect(verticalRoads)
        val missing = line.firstOrNull { it !in covered }
        require(missing == null) { "道路がありません (${missing?.x},${missing?.y})" }
        val remaining = (horizontalRoads - removedHorizontal) + (verticalRoads - removedVertical)
        val cutOff = plotRects.filterValues { rect -> rect.borderNeighbors().none { it in remaining } }
        require(cutOff.isEmpty()) { "接道しなくなる区画があります: ${cutOff.keys.map { it.raw }.sorted().joinToString(", ")}" }
        horizontalRoads.removeAll(removedHorizontal)
        verticalRoads.removeAll(removedVertical)
        return line.size
    }

    /*
    {
      "責務": { "removePlot": "敷地を撤去して、セルを空き地に戻す" },
      "引数": { "id": "敷地ID" },
      "副作用": { "plotOwner": "敷地のセルを外す", "plotRects": "敷地を外す" },
      "エラー": { "IllegalArgumentException": "敷地がない" }
    }
    */
    fun removePlot(id: PlotId) {
        require(id in plotRects) { "敷地がありません" }
        plotOwner.values.removeAll { it == id }
        plotRects.remove(id)
    }

    fun hasPlot(id: PlotId): Boolean = id in plotRects

    /*
    {
      "責務": { "plotAt": "セルを占める敷地のIDを返す" },
      "処理": ["持ち主の表から引く"],
      "引数": { "cell": "調べるセル" },
      "戻り値": { "id": "敷地ID。敷地が無ければnull" }
    }
    */
    fun plotAt(cell: CellPos): PlotId? = plotOwner[cell]

    /*
    {
      "責務": { "hasFrontage": "矩形が道路に辺で接しているか返す" },
      "処理": ["矩形の外側の隣のセルに道路があるか調べる"],
      "引数": { "rect": "敷地の矩形" },
      "戻り値": { "frontage": "接していればtrue" }
    }
    */
    fun hasFrontage(rect: PlotRect): Boolean = rect.borderNeighbors().any { it in horizontalRoads || it in verticalRoads }

    /*
    {
      "責務": { "exportLayout": "道路と敷地の配置を、保存用の値として返す" },
      "処理": ["道路と敷地の写しを作る"],
      "戻り値": { "state": "配置の状態" }
    }
    */
    fun exportLayout(): LayoutState = LayoutState(horizontalRoads.toSet(), verticalRoads.toSet(), plotRects.toMap())

    /*
    {
      "責務": { "restoreRoads": "保存された道路を、空の配置へ戻す（範囲・水域を検査する）" },
      "処理": ["配置が空であることを確かめる", "各セルが範囲内・水域外であることを確かめる", "道路を登録する"],
      "引数": { "horizontal": "東西向きの道路", "vertical": "南北向きの道路" },
      "副作用": { "horizontalRoads": "道路を追加する", "verticalRoads": "道路を追加する" },
      "エラー": { "IllegalArgumentException": "配置が空でない、または道路が範囲外・水域にある" }
    }
    */
    fun restoreRoads(horizontal: Set<CellPos>, vertical: Set<CellPos>) {
        require(horizontalRoads.isEmpty() && verticalRoads.isEmpty() && plotRects.isEmpty()) { "配置が空ではありません" }
        for (cell in horizontal + vertical) {
            val reason = cellBlocker(cell)
            require(reason == null) { "保存された道路が配置できません (${cell.x},${cell.y}): $reason" }
        }
        horizontalRoads.addAll(horizontal)
        verticalRoads.addAll(vertical)
    }

    /*
    {
      "責務": { "terrainGrid": "地形（範囲と水域）を読み取り専用で返す" },
      "処理": ["不変の地形をそのまま返す"],
      "戻り値": { "terrain": "地形" }
    }
    */
    fun terrainGrid(): TerrainGrid = terrain

    /*
    {
      "責務": { "roadCells": "道路のセルの写しを返す（表示用）" },
      "処理": ["道路の集合を複製して返す"],
      "戻り値": { "cells": "道路のセル" }
    }
    */
    fun roadCells(): Set<CellPos> = horizontalRoads + verticalRoads

    /*
    {
      "責務": { "intersectionCells": "東西と南北の両方の道路が同じセルにある点（交差点、または角・T字の接続点）を返す" },
      "処理": ["東西向きと南北向きの両方にあるセルを集める（直交する交差のほか、角や T 字の接続も含む）"],
      "戻り値": { "cells": "交差点のセル" }
    }
    */
    fun intersectionCells(): Set<CellPos> = horizontalRoads.intersect(verticalRoads)

    /*
    {
      "責務": { "plotCellOwners": "敷地のセルと、その敷地IDの写しを返す（表示用）" },
      "処理": ["持ち主の表を複製して返す"],
      "戻り値": { "owners": "セル → 敷地ID" }
    }
    */
    fun plotCellOwners(): Map<CellPos, PlotId> = plotOwner.toMap()

    /*
    {
      "責務": { "roadCellCount": "道路のセル数を返す" },
      "処理": ["道路の集合の件数を返す"],
      "戻り値": { "count": "道路のセル数" }
    }
    */
    fun roadCellCount(): Int = roadCells().size

    /*
    {
      "責務": { "cellBlocker": "セルが共通に使えない理由（範囲外・水域）を返す" },
      "処理": ["範囲外か調べる", "水域か調べる"],
      "引数": { "cell": "調べるセル" },
      "戻り値": { "reason": "使えない理由。使えるならnull" }
    }
    */
    private fun cellBlocker(cell: CellPos): String? = when {
        !terrain.contains(cell) -> "マップの外です"
        terrain.isWater(cell) -> "水域です"
        else -> null
    }

    /*
    {
      "責務": { "plotCellBlocker": "敷地のセルが使えない理由を返す" },
      "処理": ["共通の理由（範囲外・水域）を調べる", "道路、他の敷地の順に調べる"],
      "引数": { "cell": "調べるセル" },
      "戻り値": { "reason": "使えない理由。使えるならnull" }
    }
    */
    private fun plotCellBlocker(cell: CellPos): String? {
        cellBlocker(cell)?.let { return it }
        if (cell in horizontalRoads || cell in verticalRoads) return "道路と重なります"
        if (cell in plotOwner) return "他の敷地と重なります"
        return null
    }

    /*
    {
      "責務": { "straightLine": "始点と終点を結ぶ直線上の全セルを、始点側から並べる" },
      "処理": ["同じ行か同じ列か検査する", "範囲の端から端まで並べる"],
      "引数": { "from": "始点", "to": "終点" },
      "戻り値": { "cells": "直線上のセル（両端を含む）" },
      "エラー": { "IllegalArgumentException": "斜めの指定" }
    }
    */
    private fun straightLine(from: CellPos, to: CellPos): List<CellPos> {
        require(from.x == to.x || from.y == to.y) { "道路は直線でなければなりません（斜めは未対応）" }
        return if (from.x == to.x) {
            (minOf(from.y, to.y)..maxOf(from.y, to.y)).map { CellPos(from.x, it) }
        } else {
            (minOf(from.x, to.x)..maxOf(from.x, to.x)).map { CellPos(it, from.y) }
        }
    }
}
