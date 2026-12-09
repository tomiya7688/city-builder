package com.tomiya.citybuilder.process

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

/*
{
  "責務": { "EconomyBalanceReaderTest": "経済のバランスの設定の読み込みが、正しい値を読み、不正な設定を拒否することを確かめる" },
  "処理": ["正しい設定を読んで値を確かめる", "欠落・未知・重複・不正な値・不明な商品を拒否することを確かめる"],
  "補足": ["設定の文字列はテスト内に置く（既定の数値は持たない設計）"]
}
*/
final class EconomyBalanceReaderTest {

    /*
    {
      "責務": { "validText": "全てのキーを含む正しい設定の文字列を返す" },
      "戻り値": { "text": "設定の文字列" }
    }
    */
    private fun validText(): String = """
        # テスト用の設定
        economy.periodMs=10
        store.slotUnits=4
        production.slotUnits=3
        purchase.FOOD=0
        purchase.DAILY_GOODS=1
        purchase.BUILDING_MATERIAL=0
        purchase.FUEL=0
        purchase.INDUSTRIAL_MATERIAL=0
        recipe.INDUSTRIAL_MATERIAL.DAILY_GOODS=2
    """.trimIndent()

    /*
    {
      "責務": { "withoutLine": "正しい設定から、指定の接頭辞で始まる行を除いた設定を返す" },
      "引数": { "prefix": "除く行の接頭辞" },
      "戻り値": { "text": "除いた後の設定" }
    }
    */
    private fun withoutLine(prefix: String): String =
        validText().lines().filterNot { it.startsWith(prefix) }.joinToString("\n")

    /*
    {
      "責務": { "readsValidText": "正しい設定が、期間・枠・購買・式を正しく読むことを確かめる" },
      "処理": ["読んで期間と枠を確かめる", "購買の量と式を確かめる"],
      "補足": ["空行と # の注釈は無視される"]
    }
    */
    @Test
    fun readsValidText() {
        val balance = EconomyBalanceReader.parse(validText())
        assertEquals(10L, balance.periodMs)
        assertEquals(4L, balance.storeSlotUnits)
        assertEquals(3L, balance.productionSlotUnits)
        assertEquals(1L, balance.purchaseQuantities.perResident(GoodCategory.DAILY_GOODS))
        assertEquals(
            listOf(ProductionRecipe(GoodCategory.INDUSTRIAL_MATERIAL, GoodCategory.DAILY_GOODS, 2L)),
            balance.recipes,
        )
    }

    /*
    {
      "責務": { "missingKeyIsRejected": "必須のキーが無い設定が拒否されることを確かめる" },
      "処理": ["期間の行を除いて読み、例外を確かめる"],
      "エラー": { "IllegalArgumentException": "期待どおり発生する" }
    }
    */
    @Test
    fun missingKeyIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            EconomyBalanceReader.parse(withoutLine("economy.periodMs"))
        }
    }

    /*
    {
      "責務": { "unknownKeyIsRejected": "未知のキーが残る設定が拒否されることを確かめる" },
      "処理": ["未知のキーを一行足して読み、例外を確かめる"],
      "エラー": { "IllegalArgumentException": "期待どおり発生する" }
    }
    */
    @Test
    fun unknownKeyIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            EconomyBalanceReader.parse(validText() + "\nstore.typo=5")
        }
    }

    /*
    {
      "責務": { "duplicateKeyIsRejected": "同じキーが二度ある設定が拒否されることを確かめる" },
      "処理": ["期間の行を二度書いて読み、例外を確かめる"],
      "エラー": { "IllegalArgumentException": "期待どおり発生する" }
    }
    */
    @Test
    fun duplicateKeyIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            EconomyBalanceReader.parse(validText() + "\neconomy.periodMs=20")
        }
    }

    /*
    {
      "責務": { "badNumbersAreRejected": "数でない値・負の値・期間が 0 の値が拒否されることを確かめる" },
      "処理": ["数でない値を読み、例外を確かめる", "負の値を読み、例外を確かめる", "期間 0 を読み、例外を確かめる"],
      "エラー": { "IllegalArgumentException": "期待どおり発生する" }
    }
    */
    @Test
    fun badNumbersAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            EconomyBalanceReader.parse(validText().replace("store.slotUnits=4", "store.slotUnits=abc"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            EconomyBalanceReader.parse(validText().replace("store.slotUnits=4", "store.slotUnits=-1"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            EconomyBalanceReader.parse(validText().replace("economy.periodMs=10", "economy.periodMs=0"))
        }
    }

    /*
    {
      "責務": { "unknownGoodIsRejected": "商品名が不明な式が拒否されることを確かめる" },
      "処理": ["不明な商品の式を読み、例外を確かめる"],
      "エラー": { "IllegalArgumentException": "期待どおり発生する" }
    }
    */
    @Test
    fun unknownGoodIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            EconomyBalanceReader.parse(validText().replace("recipe.INDUSTRIAL_MATERIAL.DAILY_GOODS", "recipe.GOLD.DAILY_GOODS"))
        }
    }

    /*
    {
      "責務": { "sameInputAndOutputIsRejected": "原料と製品が同じ式が拒否されることを確かめる" },
      "処理": ["原料と製品が同じ式を読み、例外を確かめる"],
      "エラー": { "IllegalArgumentException": "期待どおり発生する" }
    }
    */
    @Test
    fun sameInputAndOutputIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            EconomyBalanceReader.parse(validText().replace("recipe.INDUSTRIAL_MATERIAL.DAILY_GOODS", "recipe.DAILY_GOODS.DAILY_GOODS"))
        }
    }
}
