package com.tomiya.citybuilder.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 画面の設定の読み取りと検証を確かめる
final class GraphicsSettingsTest {

    // 設定が無い時は既定値になることを確かめる
    @Test
    fun emptyTextUsesDefaults() {
        assertEquals(GraphicsSettings(), GraphicsSettings.fromText(""))
    }

    // 有効な値が型に直って読み取られ、他の接頭辞は無視されることを確かめる
    @Test
    fun readsValuesAndIgnoresOtherPrefixes() {
        val settings = GraphicsSettings.fromText("graphics.width=1280\ngraphics.height=720\ngraphics.fps=30\ngraphics.vsync=true\ngraphics.font_size=28\nsimulation.step_ms=500")
        assertEquals(GraphicsSettings(1280, 720, 30, true, 28), settings)
    }

    // 範囲外・数値でない・真偽値でない・未知のキーは拒否されることを確かめる
    @Test
    fun rejectsBadValues() {
        assertThrows(IllegalArgumentException::class.java) { GraphicsSettings.fromText("graphics.fps=1000") }
        assertThrows(IllegalArgumentException::class.java) { GraphicsSettings.fromText("graphics.width=abc") }
        assertThrows(IllegalArgumentException::class.java) { GraphicsSettings.fromText("graphics.vsync=yes") }
        assertThrows(IllegalArgumentException::class.java) { GraphicsSettings.fromText("graphics.shadow=on") }
    }

    // 描画の細かさの既定値は中（medium）になることを確かめる
    @Test
    fun renderQualityDefaultsToMedium() {
        assertEquals(RenderQuality.MEDIUM, GraphicsSettings().renderQuality)
        assertEquals(RenderQuality.MEDIUM, GraphicsSettings.fromText("").renderQuality)
    }

    // 描画の細かさの不正な値は既定（medium）に戻り、例外にならないことを確かめる
    @Test
    fun invalidRenderQualityFallsBackToMedium() {
        assertEquals(RenderQuality.MEDIUM, GraphicsSettings.fromText("graphics.render_quality=ultra").renderQuality)
        assertEquals(RenderQuality.MEDIUM, GraphicsSettings.fromText("graphics.render_quality=HIGH").renderQuality)
    }

    // 描画の細かさごとの多重サンプリングの数（low は 0、medium は 2、high は 4）になることを確かめる
    @Test
    fun renderQualityMapsToSamples() {
        assertEquals(0, RenderQuality.LOW.samples)
        assertEquals(2, RenderQuality.MEDIUM.samples)
        assertEquals(4, RenderQuality.HIGH.samples)
    }

    // 描画の細かさの有効な値（low・high）が型に直って読み取られることを確かめる
    @Test
    fun readsRenderQuality() {
        assertEquals(RenderQuality.LOW, GraphicsSettings.fromText("graphics.render_quality=low").renderQuality)
        assertEquals(RenderQuality.HIGH, GraphicsSettings.fromText("graphics.render_quality=high").renderQuality)
    }
}
