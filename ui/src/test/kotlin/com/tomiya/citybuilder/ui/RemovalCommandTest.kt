package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.CellPos
import com.tomiya.citybuilder.process.PlotId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// 道路撤去と区画撤去の一行が、操作に解析されることを確認する
final class RemovalCommandTest {

    @Test
    fun parsesRoadAndPlotRemoval() {
        val road = OperationParser.parse("道路撤去 1 2 3 2", 1)
        assertEquals(ParsedOperation(RemoveRoadOperation(CellPos(1, 2), CellPos(3, 2))), road)
        val plot = OperationParser.parse("区画撤去 4", 1)
        assertEquals(ParsedOperation(RemovePlotOperation(PlotId(4L))), plot)
        assertTrue(OperationParser.parse("区画撤去 0", 1) is ParseRejected)
        assertTrue(OperationParser.parse("道路撤去 1 2", 1) is ParseRejected)
    }
}
