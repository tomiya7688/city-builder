package com.tomiya.citybuilder.process

/*
{
  "責務": { "AbandonmentDue": "空室の建物が放棄される時刻の予定（イベントの内容）を表す" },
  "フィールド": { "building": "放棄を予定する建物" },
  "処理": ["値を保持する"],
  "補足": ["完成の予定（BuildingId）と区別するために別の種類にする（保存では種類3）"]
}
*/
@JvmInline
value class AbandonmentDue(val building: BuildingId)
