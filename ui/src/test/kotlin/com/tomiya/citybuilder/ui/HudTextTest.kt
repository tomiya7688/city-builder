package com.tomiya.citybuilder.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/*
{
  "責務": { "HudTextTest": "上部バーの一行が、時刻・残高・操作モードを順に含むことを確かめる" }
}
*/
final class HudTextTest {

    /*
    {
      "責務": { "lineKeepsTimeBalanceAndMode": "時刻・残高・操作モードが、この順で一行に並ぶ" }
    }
    */
    @Test
    fun lineKeepsTimeBalanceAndMode() {
        val line = HudText.line("時刻: 4000 ミリ秒", 900L, "区画")
        assertEquals("時刻: 4000 ミリ秒\u3000残高 900\u3000操作 区画", line)
    }
}
