package com.tomiya.citybuilder.process

/*
{
  "責務": { "PlotRect": "敷地の矩形（左下の角と幅・高さ）を表す" },
  "フィールド": {
    "origin": "左下の角のセル",
    "width": "東西のセル数（1以上）",
    "height": "南北のセル数（1以上）"
  },
  "処理": ["矩形に含まれるセルを列挙する", "矩形の外側で接する四辺の隣のセルを列挙する"],
  "エラー": { "IllegalArgumentException": "幅または高さが1未満" },
  "補足": ["道路に接しているかは CityLayout が判定する"]
}
*/
final data class PlotRect(
    val origin: CellPos,
    val width: Int,
    val height: Int,
) {
    init {
        // 敷地は少なくとも1セルを持つ
        require(width >= 1 && height >= 1) { "敷地の幅と高さは1以上である必要があります: ${width}x$height" }
    }

    /*
    {
      "責務": { "cells": "敷地に含まれる全セルを返す" },
      "処理": ["左下から順に矩形の全セルを作る"],
      "戻り値": { "cells": "敷地のセル一覧" }
    }
    */
    fun cells(): List<CellPos> = (0 until width).flatMap { dx ->
        (0 until height).map { dy -> CellPos(origin.x + dx, origin.y + dy) }
    }

    /*
    {
      "責務": { "borderNeighbors": "敷地の外側で辺に接するセルを返す（接道の判定に使う）" },
      "処理": ["各セルの四方の隣を集める", "敷地の内側にあるセルを除く"],
      "戻り値": { "cells": "敷地の外側の隣接セルの集合" }
    }
    */
    fun borderNeighbors(): Set<CellPos> {
        val inside = cells().toSet()
        return cells().flatMapTo(HashSet()) { it.neighbors4() }.filterTo(HashSet()) { it !in inside }
    }
}
