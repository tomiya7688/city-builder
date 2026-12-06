package com.tomiya.citybuilder.process

/*
{
  "責務": { "EventToken": "登録したイベントを後から取消すための識別子" },
  "フィールド": { "raw": "キューが採番した安定順序番号（登録順に増える）" },
  "処理": ["番号を保持する"],
  "補足": ["取消しと失効判定にだけ使う", "番号から時刻や種類を推定してはならない"]
}
*/
@JvmInline
value class EventToken(val raw: Long)
