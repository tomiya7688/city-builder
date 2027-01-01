package com.tomiya.citybuilder.ui

import com.tomiya.citybuilder.process.BuildingId
import com.tomiya.citybuilder.process.CellPos
import com.tomiya.citybuilder.process.PlotId
import com.tomiya.citybuilder.process.PlotRect
import com.tomiya.citybuilder.process.ZoneUse

/*
{
  "責務": { "Operation": "CLI と GUI が共有する、都市の操作の一つを表す（解析の結果）" },
  "処理": ["一行の文字を解析した結果として、操作の種類と引数を持つ", "実行は持たない（Process の操作を呼ぶ側が行う）"],
  "補足": ["種類ごとに値を持つ。増やす時は OperationParser と同じ変更で対応する"]
}
*/
sealed interface Operation

/*
{
  "責務": { "RoadOperation": "道路を引く操作（CityCommands.placeRoad）" },
  "フィールド": { "from": "始点", "to": "終点" }
}
*/
final data class RoadOperation(val from: CellPos, val to: CellPos) : Operation

/*
{
  "責務": { "PlotOperation": "区画を置く操作（CityCommands.placePlot）" },
  "フィールド": { "id": "区画の番号", "rect": "敷地の範囲" }
}
*/
final data class PlotOperation(val id: PlotId, val rect: PlotRect) : Operation

/*
{
  "責務": { "ZoneOperation": "区画の用途を決める操作（CityCommands.zonePlot）" },
  "フィールド": { "plot": "区画の番号", "use": "用途" }
}
*/
final data class ZoneOperation(val plot: PlotId, val use: ZoneUse) : Operation

/*
{
  "責務": { "BuildOperation": "建設を始める操作（CityCommands.startBuilding）" },
  "フィールド": { "id": "建物の番号", "plot": "区画の番号", "use": "用途", "durationMs": "建設の期間（ミリ秒）", "capacity": "容量" }
}
*/
final data class BuildOperation(
    val id: BuildingId,
    val plot: PlotId,
    val use: ZoneUse,
    val durationMs: Long,
    val capacity: Int,
) : Operation

/*
{
  "責務": { "ExpandOperation": "期ごとの上限つきで建物を増やす操作（CityCommands.expandBuilding）" },
  "フィールド": { "id": "建物の番号", "plot": "区画の番号", "use": "用途", "durationMs": "建設の期間（ミリ秒）", "capacity": "容量" },
  "補足": ["上限・学校の除外の判定は CityCommands 側で行い、この操作は引数を運ぶだけ"]
}
*/
final data class ExpandOperation(
    val id: BuildingId,
    val plot: PlotId,
    val use: ZoneUse,
    val durationMs: Long,
    val capacity: Int,
) : Operation

/*
{
  "責務": { "DemolishOperation": "建物を撤去する操作（CityCommands.demolishBuilding）" },
  "フィールド": { "id": "建物の番号" }
}
*/
final data class DemolishOperation(val id: BuildingId) : Operation

/*
{
  "責務": { "EconomyOperation": "商品ごとの在庫・不足・輸送中を表示する操作" }
}
*/
data object EconomyOperation : Operation

/*
{
  "責務": { "AdvanceOperation": "論理時刻を指定の時刻まで進める操作（WorldStepRunner.advanceTo）" },
  "フィールド": { "targetMs": "進める先の時刻（ミリ秒）" }
}
*/
final data class AdvanceOperation(val targetMs: Long) : Operation

/*
{
  "責務": { "AdvanceStepsOperation": "一歩の長さ（simulation.step_ms）の、指定の歩数ぶん時刻を進める操作" },
  "フィールド": { "steps": "進める歩数（1 以上）" },
  "補足": ["一歩の長さは実行の時に決まるため、この操作は歩数だけを持つ"]
}
*/
final data class AdvanceStepsOperation(val steps: Long) : Operation

/*
{
  "責務": { "StatusOperation": "時刻、建物の数、住民の数を表示する操作" }
}
*/
data object StatusOperation : Operation

/*
{
  "責務": { "HelpOperation": "操作の書き方を表示する操作" }
}
*/
data object HelpOperation : Operation

/*
{
  "責務": { "SaveOperation": "都市の状態を保存先名で保存する操作（Data 層への接続は呼び出し側が渡す）" },
  "フィールド": { "name": "保存先の名前" }
}
*/
final data class SaveOperation(val name: String) : Operation

/*
{
  "責務": { "LoadOperation": "保存先名から都市の状態を読み込む操作（Data 層への接続は呼び出し側が渡す）" },
  "フィールド": { "name": "読み込む保存先の名前" }
}
*/
final data class LoadOperation(val name: String) : Operation

/*
{
  "責務": { "UtilitySupplyOperation": "インフラ設備の供給量を設定する操作" }
}
*/
final data class UtilitySupplyOperation(
    val kind: com.tomiya.citybuilder.process.UtilityKind,
    val building: BuildingId,
    val amount: Long,
) : Operation

/*
{
  "責務": { "UtilityDemandOperation": "インフラ需要建物の需要量を設定する操作" }
}
*/
final data class UtilityDemandOperation(
    val kind: com.tomiya.citybuilder.process.UtilityKind,
    val building: BuildingId,
    val amount: Long,
) : Operation

/*
{
  "責務": { "UtilityConnectOperation": "2 つの建物をインフラ網で接続する操作" }
}
*/
final data class UtilityConnectOperation(
    val kind: com.tomiya.citybuilder.process.UtilityKind,
    val a: BuildingId,
    val b: BuildingId,
) : Operation

/*
{
  "責務": { "ServiceCapacityOperation": "公共サービス施設の処理能力を設定する操作" }
}
*/
final data class ServiceCapacityOperation(
    val kind: com.tomiya.citybuilder.process.PublicServiceKind,
    val building: BuildingId,
    val capacity: Long,
) : Operation

/*
{
  "責務": { "ServiceDemandOperation": "公共サービスの総需要を設定する操作" }
}
*/
final data class ServiceDemandOperation(
    val kind: com.tomiya.citybuilder.process.PublicServiceKind,
    val amount: Long,
) : Operation

/*
{
  "責務": { "ClimateStatusOperation": "季節・天候・災害・域外来訪者の概要を表示する操作" }
}
*/
data object ClimateStatusOperation : Operation

/*
{
  "責務": { "SetClimateOperation": "季節と天候を更新する操作" }
}
*/
final data class SetClimateOperation(
    val season: com.tomiya.citybuilder.process.Season,
    val weather: com.tomiya.citybuilder.process.WeatherKind,
) : Operation

/*
{
  "責務": { "DisasterTriggerOperation": "災害を発生させる操作" }
}
*/
final data class DisasterTriggerOperation(
    val id: com.tomiya.citybuilder.process.DisasterId,
    val kind: com.tomiya.citybuilder.process.DisasterKind,
    val severity: Int,
) : Operation

/*
{
  "責務": { "DisasterResolveOperation": "進行中の災害を復旧する操作" }
}
*/
final data class DisasterResolveOperation(
    val id: com.tomiya.citybuilder.process.DisasterId,
) : Operation

/*
{
  "責務": { "ResourceSetOperation": "敷地の資源残量を設定する操作" }
}
*/
final data class ResourceSetOperation(
    val plot: PlotId,
    val kind: com.tomiya.citybuilder.process.ResourceKind,
    val amount: Long,
) : Operation

/*
{
  "責務": { "ResourceExtractOperation": "敷地から資源を採取する操作" }
}
*/
final data class ResourceExtractOperation(
    val plot: PlotId,
    val kind: com.tomiya.citybuilder.process.ResourceKind,
    val amount: Long,
) : Operation

/*
{
  "責務": { "TradeOperation": "域外との輸出入を記録する操作" }
}
*/
final data class TradeOperation(
    val isExport: Boolean,
    val good: com.tomiya.citybuilder.process.GoodCategory,
    val amount: Long,
) : Operation

/*
{
  "責務": { "VisitorsOperation": "域外からの来訪者数を記録する操作" }
}
*/
final data class VisitorsOperation(val count: Long) : Operation

/*
{
  "責務": { "DistrictPolicyOperation": "地区政策を登録・更新する操作" }
}
*/
final data class DistrictPolicyOperation(
    val id: com.tomiya.citybuilder.process.DistrictId,
    val policy: com.tomiya.citybuilder.process.DistrictPolicy,
) : Operation

/*
{
  "責務": { "DistrictAssignOperation": "建物を地区へ所属させる操作" }
}
*/
final data class DistrictAssignOperation(
    val building: BuildingId,
    val district: com.tomiya.citybuilder.process.DistrictId,
) : Operation

/*
{
  "責務": { "TransitLineAddOperation": "公共交通の路線を登録する操作" }
}
*/
final data class TransitLineAddOperation(
    val line: com.tomiya.citybuilder.process.TransitLine,
) : Operation

/*
{
  "責務": { "ViewOperation": "視点（カメラ）への命令を運ぶ操作。盤面の状態は変えず、カメラへの指示として返す" },
  "フィールド": { "command": "視点の命令（回転・傾き・ズーム・戻す）" },
  "処理": ["OperationRunner は盤面へ触れず、表示の文字だけを返す", "カメラへの反映は、この操作を受けた画面の側が行う"],
  "補足": ["CityBuilderApp への接続は画面の側の変更で行う"]
}
*/
final data class ViewOperation(val command: ViewCommand) : Operation

/*
{
  "責務": { "SettingsViewOperation": "画面と処理の設定の現在の値を表示する操作（SettingsOperation.show）" },
  "補足": ["表示だけを行い、値は変えない", "引数を付けた場合は解析の段階で拒否する"]
}
*/
data object SettingsViewOperation : Operation

/*
{
  "責務": { "RemoveRoadOperation": "道路を撤去する操作" },
  "フィールド": { "from": "始点のセル", "to": "終点のセル" }
}
*/
final data class RemoveRoadOperation(val from: CellPos, val to: CellPos) : Operation

/*
{
  "責務": { "RemovePlotOperation": "敷地（区画）を撤去する操作" },
  "フィールド": { "id": "敷地ID" }
}
*/
final data class RemovePlotOperation(val id: PlotId) : Operation

/*
{
  "責務": { "EvictOperation": "住宅の住民全員を退去させる操作" },
  "フィールド": { "id": "建物ID" }
}
*/
final data class EvictOperation(val id: BuildingId) : Operation
