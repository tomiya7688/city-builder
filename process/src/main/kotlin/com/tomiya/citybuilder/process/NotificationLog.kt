package com.tomiya.citybuilder.process

/*
{
  "責務": { "NotificationLog": "都市の出来事（完成・撤去など）を時刻つきで、上限まで新しい順に保持する" },
  "フィールド": {
    "capacity": "保持する件数の上限（1以上）",
    "entries": "通知の一覧（古いものから順。上限を超えたら古いものを捨てる、非公開）"
  },
  "処理": ["出来事を時刻つきで記録する", "上限を超えたら一番古い記録を捨てる", "新しい順に並べて返す"],
  "副作用": { "entries": "記録のたびに変わる" },
  "エラー": { "IllegalArgumentException": "上限が1未満" },
  "補足": ["通知は表示と記録のためで、都市の状態を変えない", "保存の対象にはしない（後続）"]
}
*/
final class NotificationLog(private val capacity: Int) {
    // 古いものから順に並べた通知
    private val entries = ArrayDeque<Notification>()

    init {
        // 上限は1件以上
        require(capacity >= 1) { "通知の上限は 1 以上である必要があります: $capacity" }
    }

    /*
    {
      "責務": { "record": "時刻つきで一件の出来事を記録する" },
      "処理": ["記録を末尾に加える", "上限を超えたら先頭（最も古い）を捨てる"],
      "引数": { "atMs": "出来事の時刻", "message": "表示する文章" },
      "副作用": { "entries": "記録を追加し、古いものを捨てることがある" }
    }
    */
    fun record(atMs: Long, message: String) {
        entries.addLast(Notification(atMs, message))
        while (entries.size > capacity) entries.removeFirst()
    }

    /*
    {
      "責務": { "newest": "新しい順に、件数までの通知を返す" },
      "処理": ["末尾（新しい）から取り出す"],
      "引数": { "count": "返す件数（0以上）" },
      "戻り値": { "notifications": "新しい順の通知の一覧" }
    }
    */
    fun newest(count: Int): List<Notification> = entries.reversed().take(count)

    /*
    {
      "責務": { "Notification": "一件の出来事（時刻と文章）を表す" },
      "フィールド": { "atMs": "出来事の時刻", "message": "文章" }
    }
    */
    final data class Notification(val atMs: Long, val message: String)
}
