package com.tomiya.citybuilder.process

/*
{
  "責務": { "CellPos": "マップ上の一つのセル（一辺8m）の位置を表す" },
  "フィールド": {
    "x": "東西方向のセル番号（0から）",
    "y": "南北方向のセル番号（0から）"
  },
  "処理": ["座標を保持する", "上下左右の隣のセルを返す"],
  "補足": ["範囲の検査はTerrainGridが行う", "値の等価性で同じセルかを判定する"]
}
*/
final data class CellPos(
    val x: Int,
    val y: Int,
) {
    /*
    {
      "責務": { "neighbors4": "上下左右の四つの隣のセルを返す" },
      "処理": ["x±1、y±1の四つの位置を作る"],
      "戻り値": { "cells": "四つの隣のセル" }
    }
    */
    fun neighbors4(): List<CellPos> = listOf(
        CellPos(x - 1, y),
        CellPos(x + 1, y),
        CellPos(x, y - 1),
        CellPos(x, y + 1),
    )
}
