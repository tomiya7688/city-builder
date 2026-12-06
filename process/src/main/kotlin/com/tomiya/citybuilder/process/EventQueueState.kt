package com.tomiya.citybuilder.process

/*
{
  "責務": { "EventQueueState": "イベントキューの復元に必要な状態を一つの値にまとめる" },
  "フィールド": {
    "events": "未取出しのイベント（順序どおり、取消し済みを含まない）",
    "nextSequence": "次に採番する安定順序番号",
    "lastPopped": "直前に取り出したイベント（無ければnull）",
    "eventsAtLastInstant": "直前の時刻に取り出した件数"
  },
  "処理": ["値を保持する"],
  "補足": ["EventQueue.exportState が作り、EventQueue.fromState が受け取る"]
}
*/
final data class EventQueueState(
    val events: List<ScheduledEvent>,
    val nextSequence: Long,
    val lastPopped: ScheduledEvent?,
    val eventsAtLastInstant: Int,
)
