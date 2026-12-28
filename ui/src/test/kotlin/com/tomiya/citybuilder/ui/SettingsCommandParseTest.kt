package com.tomiya.citybuilder.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/*
{
  "責務": { "SettingsCommandParseTest": "「設定」の解析が、表示の操作と、引数付きの拒否に分かれることを確かめる" },
  "補足": ["解析だけを確かめる（実行の結果の文字は SettingsOperationTest で確かめる）"]
}
*/
internal final class SettingsCommandParseTest {
    /*
    {
      "責務": { "bareSettingsParsesToView": "引数の無い「設定」は、表示の操作になる" },
      "処理": ["OperationParser.parse で解析し、結果が SettingsViewOperation であることを確かめる"]
    }
    */
    @Test
    fun bareSettingsParsesToView() {
        assertEquals(SettingsViewOperation, (OperationParser.parse("設定") as ParsedOperation).operation)
    }

    /*
    {
      "責務": { "settingsWithArgumentIsRejected": "引数付きの「設定」は、拒否され案内が出る" },
      "処理": ["解析の結果が ParseRejected で、理由に設定ファイルへの案内が含まれることを確かめる"]
    }
    */
    @Test
    fun settingsWithArgumentIsRejected() {
        val result = OperationParser.parse("設定 フレームの上限 30")
        assertTrue(result is ParseRejected)
        assertTrue((result as ParseRejected).reason.contains("設定ファイル"))
    }
}
