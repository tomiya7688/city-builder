package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// 循環ごとに、停止が最も古い個体が一人だけ選ばれ、循環の外の待ちは選ばれないことを確認する
final class GridlockResolverTest {

    private val s1 = SegmentId(1L)
    private val s2 = SegmentId(2L)
    private val s3 = SegmentId(3L)

    /*
    {
      "責務": { "entry": "待機列の一人を作る（テストの準備）" },
      "引数": { "segment": "区間", "id": "個体ID", "since": "停止の時刻" },
      "戻り値": { "entry": "待機列の一人" }
    }
    */
    private fun entry(segment: SegmentId, id: Long, since: Long) =
        WaitingLedger.WaitingEntry(segment, EntityId(id), SegmentId(99L), since, since)

    // 循環 s1→s2 の中で停止が最も古い個体（同じ時刻なら ID の小さい方）を一人選び、循環の外の待ちは選ばないことを確認する
    @Test
    fun oldestMemberOfCycleIsReleasedOncePerCycle() {
        val cycle = Gridlock(listOf(s1, s2))
        val waiters = listOf(
            entry(s1, 5L, since = 100L),
            entry(s2, 7L, since = 50L),
            entry(s2, 3L, since = 50L),
            entry(s3, 1L, since = 0L),
        )
        val victims = GridlockResolver().victims(listOf(cycle), waiters)
        assertEquals(setOf(EntityId(3L)), victims)
    }

    // 循環が二つあれば、それぞれから一人ずつ、重複なく選ばれることを確認する
    @Test
    fun eachCycleContributesOneVictim() {
        val cycles = listOf(Gridlock(listOf(s1, s2)), Gridlock(listOf(s3)))
        val waiters = listOf(
            entry(s1, 4L, since = 10L),
            entry(s2, 6L, since = 20L),
            entry(s3, 8L, since = 5L),
        )
        assertEquals(setOf(EntityId(4L), EntityId(8L)), GridlockResolver().victims(cycles, waiters))
        assertEquals(emptySet<EntityId>(), GridlockResolver().victims(emptyList(), waiters))
    }
}
