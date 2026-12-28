package com.tomiya.citybuilder.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// 文字の位置から、UIA 用の上端の y を求める式の試験
/*
{
  "責務": { "TextPlacementsTest": "描画の y（文字の上端）が、画面の上が原点の上端の y に正しく直ることを確かめる" },
  "補足": ["HUD の文字は、上端から HUD_BASELINE_OFFSET_PX の位置に描かれるため、矩形の上端もその位置になる"]
}
*/
internal final class TextPlacementsTest {

    // HUD の上端が、描画と同じ位置になることを確かめる
    @Test
    fun hudTopMatchesDrawnPosition() {
        val windowHeight = 720f
        val placement = TextPlacements.hud(windowHeight, "tick=0")
        assertEquals(TextPlacements.HUD_BASELINE_OFFSET_PX, TextPlacements.screenTop(windowHeight, placement))
    }

    // 帯の行が、行の間隔ごとに下へ並ぶことを確かめる
    @Test
    fun bandLinesStepDownByLineGap() {
        val windowHeight = 720f
        val blockHeight = CityBuilderApp.textBlockHeight(2)
        val lines = TextPlacements.band(blockHeight, listOf("一行目", "二行目"))
        val first = TextPlacements.screenTop(windowHeight, lines[0])
        val second = TextPlacements.screenTop(windowHeight, lines[1])
        assertEquals(CityBuilderApp.LINE_GAP, second - first)
    }
}
