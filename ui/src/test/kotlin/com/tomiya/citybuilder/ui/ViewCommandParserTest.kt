package com.tomiya.citybuilder.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/*
{
  "責務": { "ViewCommandParserTest": "視点の一行が命令へ正しく直ること、形や値が違う時に拒否と理由が返ることを確かめる" },
  "補足": ["解析だけを扱う（カメラの状態は変えない）"]
}
*/
final class ViewCommandParserTest {
    /*
    {
      "責務": { "assertRejected": "解析結果が拒否であることを確かめ、拒否の理由を返す" },
      "引数": { "line": "解析した一行" },
      "戻り値": { "String": "拒否の理由" },
      "エラー": { "AssertionError": "拒否でなければ失敗する" }
    }
    */
    private fun assertRejected(line: String): String {
        val result = ViewCommandParser.parse(line)
        assertTrue(result is ViewCommandRejected, "拒否であるべき: $line -> $result")
        return (result as ViewCommandRejected).reason
    }

    /*
    {
      "責務": { "assertCommand": "解析結果が期待の命令であることを確かめる" },
      "引数": { "line": "解析した一行", "expected": "期待の命令" },
      "エラー": { "AssertionError": "違う命令なら失敗する" }
    }
    */
    private fun assertCommand(line: String, expected: ViewCommand) {
        assertEquals(ViewCommandParsed(expected), ViewCommandParser.parse(line))
    }

    @Test
    fun 回転は整数と負の数と小数を読む() {
        assertCommand("視点 回転 15", ViewRotate(15.0))
        assertCommand("視点 回転 -90", ViewRotate(-90.0))
        assertCommand("視点 回転 0.5", ViewRotate(0.5))
    }

    @Test
    fun 傾きは増分の度を読む() {
        assertCommand("視点 傾き 10", ViewTilt(10.0))
        assertCommand("視点 傾き -2.5", ViewTilt(-2.5))
    }

    @Test
    fun ズームは正の倍率を読む() {
        assertCommand("視点 ズーム 1.5", ViewZoom(1.5))
        assertCommand("視点 ズーム 2", ViewZoom(2.0))
    }

    @Test
    fun 戻すは引数なしで既定の視点の命令になる() {
        assertCommand("視点 戻す", ViewReset)
    }

    @Test
    fun 数値の誤りは拒否される() {
        assertTrue(assertRejected("視点 回転 abc").contains("数値"))
        assertTrue(assertRejected("視点 傾き 1e3").contains("数値"))
        assertTrue(assertRejected("視点 回転 NaN").contains("数値"))
        assertTrue(assertRejected("視点 傾き Infinity").contains("数値"))
        assertTrue(assertRejected("視点 ズーム 1.5.2").contains("数値"))
    }

    @Test
    fun ズームの0以下は拒否される() {
        assertTrue(assertRejected("視点 ズーム 0").contains("0 より大きい"))
        assertTrue(assertRejected("視点 ズーム -1").contains("0 より大きい"))
        assertTrue(assertRejected("視点 ズーム -0.5").contains("0 より大きい"))
    }

    @Test
    fun 引数が足りない時は拒否される() {
        assertTrue(assertRejected("視点 回転").contains("使い方"))
        assertTrue(assertRejected("視点 傾き").contains("使い方"))
        assertTrue(assertRejected("視点 ズーム").contains("使い方"))
        assertTrue(assertRejected("視点").contains("視点の命令"))
    }

    @Test
    fun 余計な引数がある時は拒否される() {
        assertTrue(assertRejected("視点 回転 15 20").contains("使い方"))
        assertTrue(assertRejected("視点 ズーム 2 3").contains("使い方"))
        assertTrue(assertRejected("視点 戻す 1").contains("使い方"))
    }

    @Test
    fun 視点で始まらない文は拒否される() {
        assertTrue(assertRejected("回転 15").contains("視点の命令"))
        assertTrue(assertRejected("視点回転 15").contains("視点の命令"))
        assertTrue(assertRejected("").contains("視点の命令"))
    }

    @Test
    fun 不明な命令は拒否される() {
        assertTrue(assertRejected("視点 移動 3").contains("不明"))
    }

    @Test
    fun 前後の空白は無視される() {
        assertCommand("  視点 回転 15  ", ViewRotate(15.0))
        assertCommand("\t視点　戻す\u3000", ViewReset)
        assertCommand("視点　ズーム　1.5", ViewZoom(1.5))
    }
}
