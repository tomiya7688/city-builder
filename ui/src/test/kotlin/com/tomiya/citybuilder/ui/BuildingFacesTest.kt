package com.tomiya.citybuilder.ui

import com.badlogic.gdx.graphics.Color
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/*
{
  "責務": { "BuildingFacesTest": "建物の 2.5D の箱の面の配置と、側面の色を確かめる" },
  "補足": ["画面の描画は行わず、矩形の計算だけを確かめる"]
}
*/
final class BuildingFacesTest {
    /*
    {
      "責務": { "sideSitsOnTheBottomAndTopSitsOnTheSide": "側面は底から立ち上がり、上面は側面の上端に乗る" },
      "処理": ["側面の下端が底に一致し、側面の上端と上面の下端が一致することを確かめる"]
    }
    */
    @Test
    fun sideSitsOnTheBottomAndTopSitsOnTheSide() {
        val side = BuildingFaces.side(left = 10f, bottom = 20f, size = 8f, cell = 12f)
        val top = BuildingFaces.top(left = 10f, bottom = 20f, size = 8f, cell = 12f)
        assertEquals(20f, side.y)
        assertTrue(side.height > 0f)
        assertEquals(side.y + side.height, top.y)
        assertEquals(side.width, top.width)
        assertEquals(top.width, top.height)
    }

    /*
    {
      "責務": { "sideIsDarkerThanTheTop": "側面の色は上面の色より暗く、不透明度は同じ" },
      "処理": ["上面の色を暗くした時、各成分が元の値より小さく、不透明度が変わらないことを確かめる"]
    }
    */
    @Test
    fun sideIsDarkerThanTheTop() {
        val top = Color(0.8f, 0.6f, 0.4f, 1f)
        val side = BuildingFaces.shade(top)
        assertTrue(side.r < top.r && side.g < top.g && side.b < top.b)
        assertEquals(top.a, side.a)
    }
}
