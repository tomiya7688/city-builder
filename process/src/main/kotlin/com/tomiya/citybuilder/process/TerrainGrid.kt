package com.tomiya.citybuilder.process

/*
{
  "責務": { "TerrainGrid": "マップの範囲と、水域のセルを保持する（地形の最小の表現）" },
  "フィールド": {
    "width": "東西のセル数（1以上）",
    "height": "南北のセル数（1以上）",
    "water": "水域のセルの集合（非公開、生成後は変えない）"
  },
  "処理": ["範囲とセルの所属を検査する", "水域かどうかを返す"],
  "エラー": { "IllegalArgumentException": "範囲が1未満、または水域が範囲の外" },
  "補足": ["高さ・勾配・資源は今後の段階で追加する", "生成後は変更しない"]
}
*/
final class TerrainGrid(
    val width: Int,
    val height: Int,
    waterCells: Set<CellPos>,
) {
    // 水域のセル。外部には複製を返すだけで、直接変更させない
    private val water: Set<CellPos> = waterCells.toSet()

    init {
        // マップは一つ以上のセルを持つ
        require(width >= 1 && height >= 1) { "マップは1x1以上である必要があります: ${width}x$height" }
        // 水域は必ずマップの中にある
        require(water.all { contains(it) }) { "水域がマップの範囲外にあります" }
    }

    /*
    {
      "責務": { "contains": "セルがマップの範囲内にあるか返す" },
      "処理": ["x と y がそれぞれ範囲内か調べる"],
      "引数": { "cell": "調べるセル" },
      "戻り値": { "inside": "範囲内ならtrue" }
    }
    */
    fun contains(cell: CellPos): Boolean = cell.x in 0 until width && cell.y in 0 until height

    /*
    {
      "責務": { "isWater": "セルが水域かを返す" },
      "処理": ["水域の集合に含まれるか調べる"],
      "引数": { "cell": "調べるセル" },
      "戻り値": { "water": "水域ならtrue" }
    }
    */
    fun isWater(cell: CellPos): Boolean = cell in water

    /*
    {
      "責務": { "waterCells": "水域のセルの写しを返す（保存用）" },
      "処理": ["水域の集合を複製して返す"],
      "戻り値": { "cells": "水域のセル" }
    }
    */
    fun waterCells(): Set<CellPos> = water.toSet()
}
