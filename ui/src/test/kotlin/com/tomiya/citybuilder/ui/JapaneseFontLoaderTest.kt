package com.tomiya.citybuilder.ui

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 生成する文字の並びが、英数字・かな・漢字を含み、重複しないことを確認する（フォントの生成は画面で確かめる）
final class JapaneseFontLoaderTest {

    // 文字の並びに、英字・ひらがな・カタカナ・漢字が含まれることを確かめる
    @Test
    fun coversAsciiKanaAndKanji() {
        val characters = JapaneseFontLoader().glyphCharacters()
        assertTrue(characters.contains('A'))
        assertTrue(characters.contains('あ'))
        assertTrue(characters.contains('ア'))
        assertTrue(characters.contains('撤'))
        // 案内の全角の括弧も含むことを確かめる
        assertTrue(characters.contains('（'))
    }

    // 文字の並びに重複が無く、範囲外の文字を含まないことを確かめる
    @Test
    fun hasNoDuplicatesAndNoOutOfRangeCharacters() {
        val characters = JapaneseFontLoader().glyphCharacters()
        assertTrue(characters.toSet().size == characters.length)
        assertFalse(characters.contains('\u0000'))
        assertFalse(characters.contains('\u007F'))
    }
}
