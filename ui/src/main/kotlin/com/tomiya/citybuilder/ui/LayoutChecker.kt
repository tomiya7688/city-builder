package com.tomiya.citybuilder.ui

import kotlin.math.abs
import kotlin.math.pow

// 画面の要素の座標と色から、小さな欠点（コントラスト・行のずれ・余白・文字の大きさ）を計算で見つける（AI を使わない検査）
/*
{
  "責務": {
    "LayoutChecker": "要素の座標・色・大きさから、デザインの小さな欠点を計算で見つける"
  },
  "処理": ["文字と背景の WCAG コントラスト比を計算する", "同じ行の要素の上端のずれを測る", "余白の下限と、同じ種類の文字の大きさの一致を確かめる"],
  "補足": ["画像を使わない。描画の座標と色の値を入力にする"]
}
*/
final class LayoutChecker {

    companion object {
        // 本文のコントラストの下限（WCAG 2.1 AA）
        const val MIN_CONTRAST = 4.5
        // 同じ行の上端の許容差（px）
        const val ROW_TOLERANCE_PX = 2
        // 要素の内側の余白の下限（px）
        const val MIN_PADDING_PX = 12
    }

    // 検査で見つかった一つの欠点（どの要素の、どの規則か、説明）
    /*
    {
      "責務": { "Violation": "見つかった欠点を一つ表す" },
      "フィールド": { "id": "要素の名前", "rule": "違反した規則の名前", "detail": "数値を含む説明" }
    }
    */
    final data class Violation(val id: String, val rule: String, val detail: String)

    // 要素の座標・色・大きさ（検査の入力）
    /*
    {
      "責務": { "Box": "検査の対象になる一つの要素を表す" },
      "フィールド": {
        "id": "要素の名前",
        "kind": "同じ種類の要素をまとめる名前（文字の大きさを比べる単位）",
        "row": "同じ行の要素を結ぶ番号（行に属さないなら null）",
        "top": "上端の y 座標（px）",
        "padding": "内側の余白（px）",
        "fontSize": "文字の大きさ（px）",
        "textRgb": "文字の色（0 から 255 の三つ組）",
        "backgroundRgb": "背景の色（0 から 255 の三つ組）"
      }
    }
    */
    final data class Box(
        val id: String,
        val kind: String,
        val row: Int?,
        val top: Int,
        val padding: Int,
        val fontSize: Int,
        val textRgb: Triple<Int, Int, Int>,
        val backgroundRgb: Triple<Int, Int, Int>,
    )

    // すべての要素を検査し、見つかった欠点の一覧を返す
    /*
    {
      "責務": { "check": "要素の一覧から、規則ごとの欠点を集める" },
      "処理": ["要素ごとに、コントラスト・余白を確かめる", "行ごとに上端のずれを確かめる", "種類ごとに文字の大きさの一致を確かめる"],
      "引数": { "boxes": "検査する要素の一覧" },
      "戻り値": { "List<Violation>": "見つかった欠点。無ければ空" },
      "副作用": { "なし": "入力を変えない" },
      "補足": ["欠点の順番は、要素の順と規則の順による"]
    }
    */
    fun check(boxes: List<Box>): List<Violation> {
        val found = mutableListOf<Violation>()
        for (box in boxes) {
            val ratio = contrastRatio(box.textRgb, box.backgroundRgb)
            if (ratio < MIN_CONTRAST) {
                found += Violation(box.id, "contrast", "コントラスト比 %.2f が下限 %.1f 未満".format(ratio, MIN_CONTRAST))
            }
            if (box.padding < MIN_PADDING_PX) {
                found += Violation(box.id, "padding", "余白 ${box.padding}px が下限 ${MIN_PADDING_PX}px 未満")
            }
        }
        // 同じ行の要素の上端を比べる（行に属さない要素は比べない）
        for (row in boxes.filter { it.row != null }.groupBy { it.row }.values) {
            val anchor = row.first()
            for (box in row.drop(1)) {
                if (abs(box.top - anchor.top) > ROW_TOLERANCE_PX) {
                    found += Violation(box.id, "row-offset", "上端が ${anchor.id} と ${abs(box.top - anchor.top)}px ずれている")
                }
            }
        }
        // 同じ種類の要素の文字の大きさを比べる
        for (kind in boxes.groupBy { it.kind }.values) {
            val sizes = kind.map { it.fontSize }.distinct()
            if (sizes.size > 1) {
                for (box in kind) {
                    found += Violation(box.id, "font-size", "同じ種類の文字の大きさが揃っていない（${sizes.joinToString()}px）")
                }
            }
        }
        return found
    }

    // 二つの色の WCAG コントラスト比（1 から 21）を返す
    /*
    {
      "責務": { "contrastRatio": "二つの sRGB 色の WCAG 2.1 のコントラスト比を計算する" },
      "処理": ["各成分を相対輝度に直す", "明るい方と暗い方の比を、0.05 を足して求める"],
      "引数": { "a": "一方の色", "b": "他方の色" },
      "戻り値": { "Double": "1 から 21 の比" },
      "副作用": { "なし": "計算だけを行う" }
    }
    */
    fun contrastRatio(a: Triple<Int, Int, Int>, b: Triple<Int, Int, Int>): Double {
        val la = luminance(a)
        val lb = luminance(b)
        val light = maxOf(la, lb)
        val dark = minOf(la, lb)
        return (light + 0.05) / (dark + 0.05)
    }

    // sRGB の色の相対輝度（0 から 1）を返す
    /*
    {
      "責務": { "luminance": "sRGB の色の相対輝度（WCAG の定義）を求める" },
      "処理": ["各成分を 0 から 1 に直し、ガンマを外す", "0.2126・0.7152・0.0722 で重み付けして足す"],
      "引数": { "rgb": "0 から 255 の色の三つ組" },
      "戻り値": { "Double": "0 から 1 の相対輝度" },
      "副作用": { "なし": "計算だけを行う" }
    }
    */
    private fun luminance(rgb: Triple<Int, Int, Int>): Double {
        fun linear(channel: Int): Double {
            val c = channel / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linear(rgb.first) + 0.7152 * linear(rgb.second) + 0.0722 * linear(rgb.third)
    }
}
