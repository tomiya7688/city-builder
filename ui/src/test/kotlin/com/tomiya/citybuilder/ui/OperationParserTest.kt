package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.BuildingId
import com.tomiya.citybuilder.process.CityWorld
import com.tomiya.citybuilder.process.GoodCategory
import com.tomiya.citybuilder.process.ProductionRecipe
import com.tomiya.citybuilder.process.PurchaseQuantities
import com.tomiya.citybuilder.process.SimulationClock
import com.tomiya.citybuilder.process.TerrainGrid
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
      "責務": { "omittedHousingCapacityUsesDefault": "住宅の建設で容量を省略すると、既定の定員（4）を使う" }
    }
    */
    @Test
    fun omittedHousingCapacityUsesDefault() {
        val parsed = OperationParser.parse("建設 5 2 住宅 60000") as ParsedOperation
        assertEquals(
            BuildOperation(BuildingId(5L), PlotId(2L), ZoneUse.RESIDENTIAL, 60000L, 4),
            parsed.operation,
        )
    }

    /*
    {
      "責務": { "omittedHousingCapacityUsesConfiguredDefault": "容量を省略した住宅は、渡された設定値の定員を使う" }
    }
    */
    @Test
    fun omittedHousingCapacityUsesConfiguredDefault() {
        val parsed = OperationParser.parse("建設 5 2 住宅 60000", 6) as ParsedOperation
        assertEquals(
            BuildOperation(BuildingId(5L), PlotId(2L), ZoneUse.RESIDENTIAL, 60000L, 6),
            parsed.operation,
        )
    }

    /*
    {
      "責務": { "explicitHousingCapacityWinsOverDefault": "容量の引数があれば、設定値より引数を優先する" }
    }
    */
    @Test
    fun explicitHousingCapacityWinsOverDefault() {
        val parsed = OperationParser.parse("建設 5 2 住宅 60000 9", 6) as ParsedOperation
        assertEquals(
            BuildOperation(BuildingId(5L), PlotId(2L), ZoneUse.RESIDENTIAL, 60000L, 9),
            parsed.operation,
        )
    }

    /*
    {
      "責務": { "omittedCapacityIsRejectedForNonResidentialUse": "住宅以外は、容量を省略すると拒否されたままである" }
    }
    */
    @Test
    fun omittedCapacityIsRejectedForNonResidentialUse() {
        for (word in listOf("商業", "工業", "オフィス", "学校")) {
            val rejected = OperationParser.parse("建設 5 2 $word 60000", 6) as ParseRejected
            assertTrue(rejected.reason.startsWith("使い方: 建設"), rejected.reason)
        }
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
    /*
    {
      "責務": { "newCity": "視点の試験に使う、小さい都市を作る" },
      "戻り値": { "CityWorld": "空の都市" }
    }
    */
    private fun newCity(): CityWorld = CityWorld.create(
        clock = SimulationClock(),
        terrain = TerrainGrid(30, 20, emptySet()),
        recipes = listOf(ProductionRecipe(GoodCategory.INDUSTRIAL_MATERIAL, GoodCategory.DAILY_GOODS, 2L)),
        productionSlotUnits = 3L,
        purchaseQuantities = PurchaseQuantities(GoodCategory.entries.associateWith { 1L }),
        storeSlotUnits = 4L,
        economyPeriodMs = 10L,
        fiscalPeriodMs = 1_000L,
        taxPerResident = 0L,
        businessTaxPerBuilding = 0L,
        buildCost = 0L,
        notificationCapacity = 10,
    )

    /*
    {
      "責務": { "parsesViewCommands": "視点の文が、視点の操作（回転・傾き・ズーム・戻す）へ直る" }
    }
    */
    @Test
    fun parsesViewCommands() {
        assertEquals(ViewOperation(ViewRotate(15.0)), (OperationParser.parse("視点 回転 15") as ParsedOperation).operation)
        assertEquals(ViewOperation(ViewTilt(-10.0)), (OperationParser.parse("視点 傾き -10") as ParsedOperation).operation)
        assertEquals(ViewOperation(ViewZoom(1.2)), (OperationParser.parse("視点 ズーム 1.2") as ParsedOperation).operation)
        assertEquals(ViewOperation(ViewReset), (OperationParser.parse("視点 戻す") as ParsedOperation).operation)
    }

    /*
    {
      "責務": { "rejectsBadViewCommands": "視点の文の形や値が違えば、理由つきで拒否する" }
    }
    */
    @Test
    fun rejectsBadViewCommands() {
        assertRejected(OperationParser.parse("視点"))
        assertRejected(OperationParser.parse("視点 ズーム 0"))
        assertRejected(OperationParser.parse("視点 回転 abc"))
        assertRejected(OperationParser.parse("視点 戻す 1"))
    }

    /*
    {
      "責務": { "viewCommandLeavesBoardAlone": "視点の操作は盤面を変えず、表示の文字だけを返す" }
    }
    */
    @Test
    fun viewCommandLeavesBoardAlone() {
        val city = newCity()
        val before = city.parts.clock.tick
        val message = OperationRunner(city).run(ViewOperation(ViewZoom(1.2)))
        assertTrue(message.contains("1.2"))
        assertEquals(before, city.parts.clock.tick)
    }

    /*
    {
      "責務": { "parsesExpandWithAllArguments": "増設の五つの引数が、順に ExpandOperation へ入る" }
    }
    */
    @Test
    fun parsesExpandWithAllArguments() {
        val parsed = OperationParser.parse("増設 5 2 商業 60000 40") as ParsedOperation
        assertEquals(
            ExpandOperation(BuildingId(5L), PlotId(2L), ZoneUse.COMMERCIAL, 60000L, 40),
            parsed.operation,
        )
    }

    /*
    {
      "責務": { "expandOmittedHousingCapacityUsesConfiguredDefault": "増設で住宅の容量を省略すると、渡された設定値の定員を使う" }
    }
    */
    @Test
    fun expandOmittedHousingCapacityUsesConfiguredDefault() {
        val parsed = OperationParser.parse("増設 5 2 住宅 60000", 6) as ParsedOperation
        assertEquals(
            ExpandOperation(BuildingId(5L), PlotId(2L), ZoneUse.RESIDENTIAL, 60000L, 6),
            parsed.operation,
        )
        val explicit = OperationParser.parse("増設 5 2 住宅 60000 9", 6) as ParsedOperation
        assertEquals(
            ExpandOperation(BuildingId(5L), PlotId(2L), ZoneUse.RESIDENTIAL, 60000L, 9),
            explicit.operation,
        )
    }

    /*
    {
      "責務": { "expandRejectsLikeBuild": "増設の形が違う時は、建設と同じ拒否（使い方の文字と同じ理由）を返す" }
    }
    */
    @Test
    fun expandRejectsLikeBuild() {
        val wrongCount = OperationParser.parse("増設 1 2") as ParseRejected
        assertTrue(wrongCount.reason.startsWith("使い方: 増設"), wrongCount.reason)
        for (word in listOf("商業", "工業", "オフィス", "学校")) {
            val rejected = OperationParser.parse("増設 5 2 $word 60000", 6) as ParseRejected
            assertTrue(rejected.reason.startsWith("使い方: 増設"), rejected.reason)
        }
        assertRejected(OperationParser.parse("増設 0 1 住宅 100 5"))
        assertRejected(OperationParser.parse("増設 1 1 公園 100 5"))
        assertRejected(OperationParser.parse("増設 1 1 住宅 -1 5"))
        assertRejected(OperationParser.parse("増設 1 1 住宅 100 0"))
    }

    /*
    {
      "責務": { "expandAcceptsFullWidthSpaces": "増設でも全角の空白を区切りとして扱う" }
    }
    */
    @Test
    fun expandAcceptsFullWidthSpaces() {
        val parsed = OperationParser.parse("増設　5　2　住宅　60000　4") as ParsedOperation
        assertEquals(
            ExpandOperation(BuildingId(5L), PlotId(2L), ZoneUse.RESIDENTIAL, 60000L, 4),
            parsed.operation,
        )
    }
}
