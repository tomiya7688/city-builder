package com.tomiya.citybuilder.data

import com.tomiya.citybuilder.shared.EntityRecord
import com.tomiya.citybuilder.shared.EventRecord
import com.tomiya.citybuilder.shared.WorldSnapshot
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// 保存形式の往復・破損検出・版の検査を確認する（RUNTIME_PROTOCOL §7、CB-SDD 6.5〜6.6）
final class WorldSnapshotCodecTest {

    private val sample = WorldSnapshot(
        tick = 3_000L,
        entities = listOf(EntityRecord(1L, 2L, 0L, 1L), EntityRecord(2L, 3L, 0L, 1L)),
        nextSequence = 7L,
        lastPopped = EventRecord(3_000L, 0, 30, 6L, 200L),
        instantPopCount = 2,
        events = listOf(EventRecord(4_000L, 0, 10, 4L, 9L)),
    )

    // 書き出して読み戻すと、同じ値になることを確認する
    @Test
    fun roundTripKeepsEveryField() {
        val codec = WorldSnapshotCodec()
        assertEquals(sample, codec.decode(codec.encode(sample, "world-01")))
    }

    // 本体が一文字でも変わればCRCで検出されることを確認する
    @Test
    fun detectsCorruptedBody() {
        val codec = WorldSnapshotCodec()
        val text = codec.encode(sample, "world-01").replace("TICK 3000", "TICK 3001")
        assertThrows(IllegalArgumentException::class.java) { codec.decode(text) }
    }

    // 未知の版の保存は読まないことを確認する（CRCが合っていても版で拒否）
    @Test
    fun rejectsUnknownFormatVersion() {
        val codec = WorldSnapshotCodec()
        val body = codec.encode(sample, "world-01").substringBeforeLast("CRC ").replaceFirst("CBSAVE 1 ", "CBSAVE 9 ")
        val text = body + "CRC " + java.util.zip.CRC32().apply { update(body.toByteArray()) }.value + "\n"
        assertThrows(IllegalArgumentException::class.java) { codec.decode(text) }
    }

    // 空のワールドIDを拒否することを確認する
    @Test
    fun rejectsBlankWorldId() {
        assertThrows(IllegalArgumentException::class.java) { WorldSnapshotCodec().encode(sample, " ") }
    }
}
