package com.tomiya.citybuilder.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

// 状態ファイルの JSON の書き方と、書き込みの重複の抑止を確かめるテスト
/*
{
  "責務": {
    "UiaStateTest": "UIA の状態ファイルの書き方（JSON の形、エスケープ、書き直しの条件）を確かめる"
  }
}
*/
final class UiaStateTest {

    /*
    {
      "責務": {
        "jsonKeepsFixedOrder": "JSON のキーが固定の順番で並び、値が正しく書かれることを確かめる"
      }
    }
    */
    @Test
    fun `JSON は固定の順番で、値を正しく書く`() {
        val state = UiaState("12:00", "操作: 道路", "> 道路 0 0", "道路を置きました", 1, 0, 0)
        assertEquals(
            "{\"clock\":\"12:00\",\"guide\":\"操作: 道路\",\"input\":\"> 道路 0 0\",\"result\":\"道路を置きました\",\"roads\":1,\"plots\":0,\"buildings\":0,\"elements\":[]}",
            state.toJson(),
        )
    }

    /*
    {
      "責務": {
        "emptyElementsKeepsShape": "要素が空の時は、追加前と同じ形で末尾が \"elements\":[] になることを確かめる"
      }
    }
    */
    @Test
    fun `要素が空なら elements は空の配列で末尾に出る`() {
        val state = UiaState("12:00", "g", "", "", 0, 0, 0, emptyList())
        assertTrue(state.toJson().endsWith("\"buildings\":0,\"elements\":[]}"))
    }

    /*
    {
      "責務": {
        "writesElementsRoleAndName": "要素を二つ入れた時、role と name が順番どおり JSON に出ることを確かめる"
      }
    }
    */
    @Test
    fun `要素の role と name を順番どおりに書く`() {
        val state = UiaState(
            "12:00", "g", "", "", 0, 0, 0,
            listOf(UiaElement("button", "道路"), UiaElement("text", "残り 3")),
        )
        assertEquals(
            "{\"clock\":\"12:00\",\"guide\":\"g\",\"input\":\"\",\"result\":\"\",\"roads\":0,\"plots\":0,\"buildings\":0," +
                "\"elements\":[{\"role\":\"button\",\"name\":\"道路\",\"x\":0,\"y\":0,\"width\":0,\"height\":0}," +
                "{\"role\":\"text\",\"name\":\"残り 3\",\"x\":0,\"y\":0,\"width\":0,\"height\":0}]}",
            state.toJson(),
        )
    }

    /*
    {
      "責務": {
        "writesElementRect": "要素の位置と大きさが、name の後に x・y・width・height の順で整数として出ることを確かめる"
      }
    }
    */
    @Test
    fun `要素の位置と大きさを name の後に x y width height の順で書く`() {
        val state = UiaState(
            "12:00", "g", "", "", 0, 0, 0,
            listOf(UiaElement("text", "HUD", x = 3, y = 700, width = 120, height = 18)),
        )
        assertTrue(
            state.toJson().endsWith(
                "\"elements\":[{\"role\":\"text\",\"name\":\"HUD\",\"x\":3,\"y\":700,\"width\":120,\"height\":18}]}",
            ),
        )
    }

    /*
    {
      "責務": {
        "escapesElementName": "要素の名前に引用符が含まれる時、JSON の正しい形でエスケープされることを確かめる"
      }
    }
    */
    @Test
    fun `要素の名前の引用符をエスケープする`() {
        val state = UiaState("", "", "", "", 0, 0, 0, listOf(UiaElement("button", "a\"b")))
        assertEquals(
            "{\"clock\":\"\",\"guide\":\"\",\"input\":\"\",\"result\":\"\",\"roads\":0,\"plots\":0,\"buildings\":0," +
                "\"elements\":[{\"role\":\"button\",\"name\":\"a\\\"b\",\"x\":0,\"y\":0,\"width\":0,\"height\":0}]}",
            state.toJson(),
        )
    }

    /*
    {
      "責務": {
        "escapesQuotesAndControlCharacters": "引用符・改行・制御文字を JSON の正しい形でエスケープすることを確かめる"
      }
    }
    */
    @Test
    fun `引用符と改行と制御文字をエスケープする`() {
        val state = UiaState("", "", "a\"b\\c\nd\u0001", "", 0, 0, 0)
        assertEquals("{\"clock\":\"\",\"guide\":\"\",\"input\":\"a\\\"b\\\\c\\nd\\u0001\",\"result\":\"\",\"roads\":0,\"plots\":0,\"buildings\":0,\"elements\":[]}", state.toJson())
    }

    /*
    {
      "責務": {
        "rewritesOnlyWhenContentChanges": "同じ内容は書き直さず、内容が変わった時だけ書き直すことを確かめる"
      }
    }
    */
    @Test
    fun `同じ内容は二回目に書き直さず、内容が変わると書き直す`(@TempDir dir: Path) {
        val target = dir.resolve("uia.json")
        val file = UiaStateFile(target)
        val first = UiaState("12:00", "g", "", "", 0, 0, 0)
        file.publish(first)
        assertEquals(first.toJson(), Files.readString(target))

        // 中身を書き換えておき、同じ状態では上書きされないことを確かめる
        Files.writeString(target, "書き換えた内容")
        file.publish(first)
        assertEquals("書き換えた内容", Files.readString(target))

        val second = UiaState("12:01", "g", "", "", 0, 0, 0)
        file.publish(second)
        assertEquals(second.toJson(), Files.readString(target))
    }
}
