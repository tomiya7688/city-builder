package com.tomiya.citybuilder.shared

/*
{
  "責務": { "WorldSnapshot": "セーブ境界での正規状態を、Dataが書式変換できる値として表す" },
  "フィールド": {
    "tick": "論理時刻（ミリ秒）",
    "entities": "全個体の移動条件（ID昇順）",
    "nextSequence": "イベントキューが次に採番する安定順序番号",
    "lastPopped": "直前に取り出したイベント（無ければnull）",
    "instantPopCount": "直前の時刻に取り出した件数（同一時刻の上限検査を再開するため）",
    "events": "未取出しのイベント（順序どおり）"
  },
  "処理": ["値を保持する"],
  "補足": ["処理ルールは持たない（Processが作り、復元する）", "イベントのpayloadは本Phaseでは64bit整数だけを扱う"]
}
*/
final data class WorldSnapshot(
    val tick: Long,
    val entities: List<EntityRecord>,
    val nextSequence: Long,
    val lastPopped: EventRecord?,
    val instantPopCount: Int,
    val events: List<EventRecord>,
)

/*
{
  "責務": { "EntityRecord": "個体一つの移動条件を保存用に表す" },
  "フィールド": {
    "id": "個体ID",
    "segmentId": "所属区間",
    "nextBoundaryId": "次の境界",
    "travelModelRevision": "移動規則の版"
  },
  "処理": ["値を保持する"]
}
*/
final data class EntityRecord(
    val id: Long,
    val segmentId: Long,
    val nextBoundaryId: Long,
    val travelModelRevision: Long,
)

/*
{
  "責務": { "EventRecord": "一つのイベントの順序キーと内容を保存用に表す" },
  "フィールド": {
    "scheduledAtMs": "処理時刻",
    "microRound": "同一時刻内のラウンド",
    "phaseOrder": "位相の順序値",
    "stableSequence": "安定順序番号",
    "payload": "イベントの内容（64bit整数）"
  },
  "処理": ["値を保持する"]
}
*/
final data class EventRecord(
    val scheduledAtMs: Long,
    val microRound: Int,
    val phaseOrder: Int,
    val stableSequence: Long,
    val payload: Long,
)
