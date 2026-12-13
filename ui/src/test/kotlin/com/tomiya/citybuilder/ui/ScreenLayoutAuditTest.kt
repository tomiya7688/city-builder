package com.tomiya.citybuilder.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// 実際の画面の定数から作った要素に、配置の欠点が無いことを確かめる（AI を使わない検査）
/*
{
  "責務": {
    "ScreenLayoutAuditTest": "今の画面の定数で、配置検査が欠点を一つも指摘しないことを確かめる"
  }
}
*/
final class ScreenLayoutAuditTest {

    // 今の画面の要素に欠点が無いことを確かめる（定数を変えて欠点が入った時に落ちる）
    /*
    {
      "責務": { "currentScreenHasNoLayoutViolation": "今の定数の画面で、配置検査の指摘が空であることを確かめる" }
    }
    */
    @Test
    fun currentScreenHasNoLayoutViolation() {
        val boxes = ScreenLayoutAudit().boxes()
        val found = LayoutChecker().check(boxes)
        assertEquals(emptyList<LayoutChecker.Violation>(), found, "今の画面に欠点: $found")
    }

    // 検査の入力が、上部バー・統計パネル・文字の帯の要素を全部含むことを確かめる
    /*
    {
      "責務": { "auditCoversHudAndPanel": "検査の入力に上部バー・統計パネル・文字の帯の要素が含まれることを確かめる" }
    }
    */
    @Test
    fun auditCoversHudAndPanel() {
        val ids = ScreenLayoutAudit().boxes().map { it.id }
        assertEquals(listOf("hud-line", "panel-line-0", "panel-line-1", "panel-line-2", "band-line-0", "band-line-1", "band-line-2"), ids)
    }

    // 窓の大きさを変えても、配置の欠点が無いことを確かめる（小さい窓から大きい窓まで）
    /*
    {
      "責務": { "layoutHasNoViolationAtOtherWindowSizes": "複数の窓の大きさで、配置検査の指摘が空であることを確かめる" },
      "処理": ["小さい・既定・大きい窓の大きさで、要素を作って検査する"]
    }
    */
    @Test
    fun layoutHasNoViolationAtOtherWindowSizes() {
        val sizes = listOf(800f to 600f, 1280f to 720f, 1920f to 1080f)
        for ((width, height) in sizes) {
            val found = LayoutChecker().check(ScreenLayoutAudit().boxes(width, height))
            assertEquals(emptyList<LayoutChecker.Violation>(), found, "${width.toInt()}x${height.toInt()} に欠点: $found")
        }
    }
}
