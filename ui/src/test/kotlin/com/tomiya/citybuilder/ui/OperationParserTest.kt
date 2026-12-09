package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.BuildingId
import com.tomiya.citybuilder.process.CellPos
import com.tomiya.citybuilder.process.PlotId
import com.tomiya.citybuilder.process.PlotRect
import com.tomiya.citybuilder.process.ZoneUse
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/*
{
  "責務": { "OperationParserTest": "CLI の一行が操作へ正しく直ること、形が違う時に理由が返ることを確かめる" },
  "補足": ["解析だけを扱う（Process の状態は変えない）"]
}
*/
final class OperationParserTest {
    /*
    {
      "責務": { "assertRejected": "解析結果が拒否であることを確かめる" },
      "引数": { "result": "解析の結果" },
      "エラー": { "AssertionError": "拒否でなければ失敗する" }
    }
    */
    private fun assertRejected(result: ParseResult) {
        assertTrue(result is ParseRejected, "拒否であるべき: $result")
    }

    /*
    {
      "責務": { "parsesRoad": "道路の操作へ直る" }
    }
    */
    @Test
    fun parsesRoad() {
        val parsed = OperationParser.parse("道路 1 2 3 4") as ParsedOperation
        assertEquals(RoadOperation(CellPos(1, 2), CellPos(3, 4)), parsed.operation)
    }

    /*
    {
      "責務": { "parsesPlotWithInclusiveCorners": "区画の範囲は両端を含めた幅と高さになる" }
    }
    */
    @Test
    fun parsesPlotWithInclusiveCorners() {
        val parsed = OperationParser.parse("区画 7 0 0 2 1") as ParsedOperation
        assertEquals(PlotOperation(PlotId(7L), PlotRect(CellPos(0, 0), 3, 2)), parsed.operation)
    }

    /*
    {
      "責務": { "rejectsReversedPlotCorners": "右下が左上より左にあると拒否する" }
    }
    */
    @Test
    fun rejectsReversedPlotCorners() {
        val rejected = OperationParser.parse("区画 7 5 5 2 9")
        assertRejected(rejected)
    }

    /*
    {
      "責務": { "parsesZoneForEveryUse": "五つの用途の語が、それぞれの用途へ直る" }
    }
    */
    @Test
    fun parsesZoneForEveryUse() {
        val pairs = listOf(
            "住宅" to ZoneUse.RESIDENTIAL,
            "商業" to ZoneUse.COMMERCIAL,
            "工業" to ZoneUse.INDUSTRIAL,
            "オフィス" to ZoneUse.OFFICE,
            "学校" to ZoneUse.SCHOOL,
        )
        for ((word, use) in pairs) {
            val parsed = OperationParser.parse("用途 3 $word") as ParsedOperation
            assertEquals(ZoneOperation(PlotId(3L), use), parsed.operation)
        }
    }

    /*
    {
      "責務": { "parsesBuildWithAllArguments": "建設の五つの引数が、順に操作へ入る" }
    }
    */
    @Test
    fun parsesBuildWithAllArguments() {
        val parsed = OperationParser.parse("建設 5 2 商業 60000 40") as ParsedOperation
        assertEquals(
            BuildOperation(BuildingId(5L), PlotId(2L), ZoneUse.COMMERCIAL, 60000L, 40),
            parsed.operation,
        )
    }

    /*
    {
      "責務": { "acceptsFullWidthSpaces": "全角の空白も区切りとして扱う" }
    }
    */
    @Test
    fun acceptsFullWidthSpaces() {
        val parsed = OperationParser.parse("撤去　3") as ParsedOperation
        assertEquals(DemolishOperation(BuildingId(3L)), parsed.operation)
    }

    /*
    {
      "責務": { "parsesNoArgumentOperations": "経済・状態・ヘルプは引数なしで操作になる" }
    }
    */
    @Test
    fun parsesNoArgumentOperations() {
        assertEquals(EconomyOperation, (OperationParser.parse("経済") as ParsedOperation).operation)
        assertEquals(StatusOperation, (OperationParser.parse("状態") as ParsedOperation).operation)
        assertEquals(HelpOperation, (OperationParser.parse("ヘルプ") as ParsedOperation).operation)
    }

    /*
    {
      "責務": { "rejectsUnknownOperationWithHint": "知らない操作は、操作の一覧を添えて拒否する" }
    }
    */
    @Test
    fun rejectsUnknownOperationWithHint() {
        val rejected = OperationParser.parse("爆破 1") as ParseRejected
        assertTrue(rejected.reason.contains("不明な操作"))
        assertTrue(rejected.reason.contains("建設"))
    }

    /*
    {
      "責務": { "rejectsWrongArgumentCount": "引数の数が違えば、使い方を返す" }
    }
    */
    @Test
    fun rejectsWrongArgumentCount() {
        val rejected = OperationParser.parse("建設 1 2") as ParseRejected
        assertTrue(rejected.reason.startsWith("使い方: 建設"))
    }

    /*
    {
      "責務": { "rejectsNegativeAndHugePlots": "負の座標と、一辺が上限を超える区画を拒否する（溢れも起きない）" }
    }
    */
    @Test
    fun rejectsNegativeAndHugePlots() {
        assertRejected(OperationParser.parse("区画 1 -5 -5 -3 -3"))
        assertRejected(OperationParser.parse("区画 1 0 0 2147483647 0"))
        assertRejected(OperationParser.parse("区画 1 0 0 2147483647 2147483647"))
        assertRejected(OperationParser.parse("区画 1 0 0 64 0"))
    }

    /*
    {
      "責務": { "acceptsZeroOriginAtMaxSide": "x1 が 0 で一辺が上限ちょうどの区画は受理する" }
    }
    */
    @Test
    fun acceptsZeroOriginAtMaxSide() {
        val parsed = OperationParser.parse("区画 1 0 0 63 63") as ParsedOperation
        assertEquals(PlotOperation(PlotId(1L), PlotRect(CellPos(0, 0), 64, 64)), parsed.operation)
    }

    /*
    {
      "責務": { "rejectsNonPositiveIdsAndBadUse": "番号が 0 以下、用途が未知、期間が負なら拒否する" }
    }
    */
    @Test
    fun rejectsNonPositiveIdsAndBadUse() {
        assertRejected(OperationParser.parse("撤去 0"))
        assertRejected(OperationParser.parse("用途 1 公園"))
        assertRejected(OperationParser.parse("建設 1 1 住宅 -1 5"))
        assertRejected(OperationParser.parse("建設 1 1 住宅 100 0"))
    }

    /*
    {
      "責務": { "rejectsExtraArgumentsForNoArgOperations": "引数を取らない操作に引数があれば拒否する" }
    }
    */
    @Test
    fun rejectsExtraArgumentsForNoArgOperations() {
        assertRejected(OperationParser.parse("経済 1"))
    }

    /*
    {
      "責務": { "emptyLineGivesHint": "空の一行は操作の一覧を返す" }
    }
    */
    @Test
    fun emptyLineGivesHint() {
        val rejected = OperationParser.parse("   ") as ParseRejected
        assertTrue(rejected.reason.contains("ヘルプ"))
    }
}
