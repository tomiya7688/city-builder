package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.SimulationSettings
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/*
{
  "責務": { "SettingsOperationTest": "「設定」の表示に全項目が出ること、引数付きは値が変わらず案内が出ることを確かめる" },
  "補足": ["表示の文字だけを扱う（設定の読み込みや都市の状態は変えない）"]
}
*/
final class SettingsOperationTest {
    /*
    {
      "責務": { "showsAllItemsWithCurrentValues": "引数が無い「設定」は、全項目を現在の値つきの行で返す" }
    }
    */
    @Test
    fun showsAllItemsWithCurrentValues() {
        val graphics = GraphicsSettings(width = 800, height = 600, fpsLimit = 0, vsync = true, fontSize = 30)
        val simulation = SimulationSettings(stepMillis = 500L, realtime = false)

        val lines = SettingsOperation.run(emptyList(), graphics, simulation).lines()

        assertEquals(8, lines.size, "全項目（画面 6 行・処理 2 行）が出るべき: $lines")
        assertTrue(lines.contains("ウィンドウの幅: 800"), "幅が出るべき: $lines")
        assertTrue(lines.contains("ウィンドウの高さ: 600"), "高さが出るべき: $lines")
        assertTrue(lines.contains("フレームの上限: 0（上限なし）"), "フレームの上限が出るべき: $lines")
        assertTrue(lines.contains("垂直同期: 有効"), "垂直同期が出るべき: $lines")
        assertTrue(lines.contains("文字の大きさ: 30"), "文字の大きさが出るべき: $lines")
        assertTrue(lines.contains("描画の細かさ: 中（medium）"), "描画の細かさが出るべき: $lines")
        assertTrue(lines.contains("一歩の長さ: 500 ミリ秒"), "一歩の長さが出るべき: $lines")
        assertTrue(lines.contains("自動の時刻の進み: 無効"), "自動の時刻の進みが出るべき: $lines")
    }

    /*
    {
      "責務": { "defaultsShowTheDefaultValues": "設定が無い時は既定値を表示する" }
    }
    */
    @Test
    fun defaultsShowTheDefaultValues() {
        val lines = SettingsOperation.show(GraphicsSettings(), SimulationSettings())

        assertTrue(lines.contains("ウィンドウの幅: 1280"), "既定の幅が出るべき: $lines")
        assertTrue(lines.contains("フレームの上限: 60"), "既定のフレームの上限が出るべき: $lines")
        assertTrue(lines.contains("一歩の長さ: 1000 ミリ秒"), "既定の一歩の長さが出るべき: $lines")
    }

    /*
    {
      "責務": { "argumentsKeepValuesAndGiveNotice": "引数付きの「設定」は案内を返し、値は変えない" }
    }
    */
    @Test
    fun argumentsKeepValuesAndGiveNotice() {
        val graphics = GraphicsSettings(width = 1024)
        val simulation = SimulationSettings(stepMillis = 200L)
        val before = SettingsOperation.show(graphics, simulation)

        val message = SettingsOperation.run(listOf("幅", "800"), graphics, simulation)

        assertEquals(SettingsOperation.CHANGE_NOTICE, message)
        assertEquals("変更は次の起動から、設定ファイルで行います", message)
        assertEquals(before, SettingsOperation.show(graphics, simulation), "引数付きで値が変わってはならない")
    }
}
