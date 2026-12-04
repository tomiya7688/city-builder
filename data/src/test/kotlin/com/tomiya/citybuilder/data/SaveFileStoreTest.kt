package com.tomiya.citybuilder.data

import com.tomiya.citybuilder.shared.EntityRecord
import com.tomiya.citybuilder.shared.EventRecord
import com.tomiya.citybuilder.shared.WorldSnapshot
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path

// セーブ枠の安全な書き込み・読込（CB-SDD 6.6）を確認する
final class SaveFileStoreTest {

    @TempDir
    lateinit var folder: Path

    private fun snapshot(tick: Long) = WorldSnapshot(
        tick = tick,
        entities = listOf(EntityRecord(1L, 2L, 0L, 1L)),
        nextSequence = 3L,
        lastPopped = null,
        instantPopCount = 0,
        events = listOf(EventRecord(tick + 1, 0, 10, 2L, 5L)),
    )

    // 保存して読み込むと同じ値になることを確認する
    @Test
    fun savedSnapshotLoadsBack() {
        val store = SaveFileStore(folder)
        store.save("slot1", snapshot(100L), "world-01")
        assertEquals(snapshot(100L), store.load("slot1"))
    }

    // 上書きすると、直前の本体がバックアップとして残ることを確認する
    @Test
    fun overwriteKeepsPreviousAsBackup() {
        val store = SaveFileStore(folder)
        store.save("slot1", snapshot(100L), "world-01")
        store.save("slot1", snapshot(200L), "world-01")
        assertEquals(snapshot(200L), store.load("slot1"))
        val backup = folder.resolve("slot1.citysave.bak")
        assertEquals(snapshot(100L), WorldSnapshotCodec().decode(Files.readString(backup)))
    }

    // 書き込みの途中で失敗しても、旧い本体は変わらず、一時ファイルも残らないことを確認する
    @Test
    fun failureBeforeReplaceKeepsOldSaveAndRemovesTemp() {
        SaveFileStore(folder).save("slot1", snapshot(100L), "world-01")
        val failing = SaveFileStore(folder, afterWrite = { throw IllegalStateException("電源断を模擬") })
        assertThrows(IllegalStateException::class.java) { failing.save("slot1", snapshot(200L), "world-01") }
        assertEquals(snapshot(100L), SaveFileStore(folder).load("slot1"))
        val leftovers = Files.list(folder).use { stream -> stream.filter { it.fileName.toString().endsWith(".tmp") }.count() }
        assertEquals(0L, leftovers)
    }

    // 壊れた本体は読み込みで拒否され、ファイルは書き換えられないことを確認する
    @Test
    fun corruptedSaveIsRejectedWithoutChangingFile() {
        val store = SaveFileStore(folder)
        store.save("slot1", snapshot(100L), "world-01")
        val file = folder.resolve("slot1.citysave")
        val damaged = Files.readString(file).replace("TICK 100", "TICK 101")
        Files.writeString(file, damaged)
        assertThrows(IllegalArgumentException::class.java) { store.load("slot1") }
        assertEquals(damaged, Files.readString(file))
    }

    // 存在しない枠の読込は NoSuchFileException になることを確認する
    @Test
    fun missingSlotThrowsNoSuchFile() {
        assertThrows(NoSuchFileException::class.java) { SaveFileStore(folder).load("nothing") }
    }

    // フォルダの外を指す枠名や空の枠名を拒否することを確認する
    @Test
    fun rejectsUnsafeSlotNames() {
        val store = SaveFileStore(folder)
        assertThrows(IllegalArgumentException::class.java) { store.save("../escape", snapshot(1L), "world-01") }
        assertThrows(IllegalArgumentException::class.java) { store.load("") }
        assertFalse(Files.exists(folder.parent.resolve("escape.citysave")))
        assertTrue(Files.list(folder).use { it.count() } == 0L)
    }
}
