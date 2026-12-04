package com.tomiya.citybuilder.data

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.util.zip.CRC32

// 保存形式の往復・破損検出・版と形式の検査を確認する（RUNTIME_PROTOCOL §7、CB-SDD 6.5）
final class WorldSnapshotCodecTest {

    // 全項目を書いて読み戻すと、同じ値になることを確認する
    @Test
    fun roundTripKeepsEveryField() {
        val codec = WorldSnapshotCodec()
        assertEquals(WorldSnapshotSamples.full(), codec.decode(codec.encode(WorldSnapshotSamples.full(), "world-01")))
    }

    // 本体が一文字でも変わればCRCで検出されることを確認する
    @Test
    fun detectsCorruptedBody() {
        val codec = WorldSnapshotCodec()
        val text = codec.encode(WorldSnapshotSamples.full(), "world-01").replace("TICK 3000", "TICK 3001")
        assertThrows(IllegalArgumentException::class.java) { codec.decode(text) }
    }

    // CRCが合っていても、未知の版は読まないことを確認する
    @Test
    fun rejectsUnknownFormatVersion() {
        val codec = WorldSnapshotCodec()
        val body = codec.encode(WorldSnapshotSamples.full(), "world-01").substringBeforeLast("CRC ").replaceFirst("CBSAVE 2 ", "CBSAVE 9 ")
        val text = body + "CRC " + CRC32().apply { update(body.toByteArray()) }.value + "\n"
        assertThrows(IllegalArgumentException::class.java) { codec.decode(text) }
    }

    // 単独の項目（TICK）が二度現れる保存を拒否することを確認する
    @Test
    fun rejectsDuplicateSingletonLine() {
        val codec = WorldSnapshotCodec()
        val body = codec.encode(WorldSnapshotSamples.full(), "world-01").substringBeforeLast("CRC ").replaceFirst("TICK 3000\n", "TICK 3000\nTICK 3000\n")
        val text = body + "CRC " + CRC32().apply { update(body.toByteArray()) }.value + "\n"
        assertThrows(IllegalArgumentException::class.java) { codec.decode(text) }
    }

    // 空のワールドIDを拒否することを確認する
    @Test
    fun rejectsBlankWorldId() {
        assertThrows(IllegalArgumentException::class.java) { WorldSnapshotCodec().encode(WorldSnapshotSamples.full(), " ") }
    }
}
