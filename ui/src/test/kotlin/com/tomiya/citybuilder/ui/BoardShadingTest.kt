package com.tomiya.citybuilder.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

/*
{
  "責務": { "BoardShadingTest": "面ごとの係数、上面の段数による明るさ、上限、成分の範囲を確かめる" }
}
*/
final class BoardShadingTest {
    /*
    {
      "責務": { "faceFactorsMatchSpec": "上面・左・右の基準係数が仕様どおりである" },
      "処理": ["各面の係数を取り出し、仕様の値と比べる"],
      "副作用": {}
    }
    */
    @Test
    fun faceFactorsMatchSpec() {
        assertEquals(1.0, BoardShading.factor(Face.TOP, 0))
        assertEquals(0.78, BoardShading.factor(Face.LEFT, 0))
        assertEquals(0.62, BoardShading.factor(Face.RIGHT, 0))
    }

    /*
    {
      "責務": { "topColorIsUnchangedAtZeroFloors": "段数 0 の上面は基準の色と同じになる" },
      "処理": ["白以外の色で、段数 0 の上面の結果が元の色と同じか比べる"],
      "副作用": {}
    }
    */
    @Test
    fun topColorIsUnchangedAtZeroFloors() {
        val base = 0x3A7BD5
        assertEquals(base, BoardShading.shade(base, Face.TOP, 0))
    }

    /*
    {
      "責務": { "topBoostCapsAtFifteenPercent": "段数が多くても上面の明るさは上限 +15% を超えず、255 を超えない" },
      "処理": [
        "段数 1 ごとに +2% になることを確かめる",
        "段数 8 以上（上限到達）と、極端に多い段数で係数が 1.15 に留まることを確かめる",
        "明るい色でも成分が 255 を超えないことを確かめる"
      ],
      "副作用": {}
    }
    */
    @Test
    fun topBoostCapsAtFifteenPercent() {
        assertEquals(1.02, BoardShading.factor(Face.TOP, 1), 1e-9)
        assertEquals(1.14, BoardShading.factor(Face.TOP, 7), 1e-9)
        assertEquals(1.15, BoardShading.factor(Face.TOP, 8), 1e-9)
        assertEquals(1.15, BoardShading.factor(Face.TOP, 1_000_000), 1e-9)
        assertEquals(0xFFFFFF, BoardShading.shade(0xFFFFFF, Face.TOP, 1_000_000))
        // 基準 0x64 = 100 に +15% で 115 = 0x73
        assertEquals(0x737373, BoardShading.shade(0x646464, Face.TOP, 99))
    }

    /*
    {
      "責務": { "eachChannelStaysInRange": "成分ごとに 0〜255 の範囲に収まり、側面の係数も正しく掛かる" },
      "処理": [
        "側面の色で、各成分が係数どおりに四捨五入されることを確かめる",
        "0 と 255 の成分が、どの面・段数でも範囲外にならないことを確かめる",
        "負の段数と範囲外の色を拒否することを確かめる"
      ],
      "副作用": {}
    }
    */
    @Test
    fun eachChannelStaysInRange() {
        // 左 0.78: R=255→199 (198.9), G=128→100 (99.84), B=0→0
        assertEquals(0xC76400, BoardShading.shade(0xFF8000, Face.LEFT, 3))
        // 右 0.62: R=255→158 (158.1), G=0→0, B=255→158
        assertEquals(0x9E009E, BoardShading.shade(0xFF00FF, Face.RIGHT, 0))
        // 白は側面で 255 × 係数の四捨五入になり、上面でも 255 に収まる
        assertEquals(0xC7C7C7, BoardShading.shade(0xFFFFFF, Face.LEFT, 0))
        assertEquals(0x9E9E9E, BoardShading.shade(0xFFFFFF, Face.RIGHT, 0))
        assertEquals(0xFFFFFF, BoardShading.shade(0xFFFFFF, Face.TOP, 7))
        assertThrows(IllegalArgumentException::class.java) { BoardShading.shade(0x123456, Face.TOP, -1) }
        assertThrows(IllegalArgumentException::class.java) { BoardShading.shade(0x1000000, Face.TOP, 0) }
    }
}
