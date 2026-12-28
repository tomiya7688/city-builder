package com.tomiya.citybuilder.process

import com.tomiya.citybuilder.shared.EntityId

/*
{
  "責務": { "WorldStepRunner": "論理時刻を進めながら、予定された出来事を順に処理し、結果を通知する" },
  "フィールド": {
    "parts": "都市の部品（参照のみ、ここで状態が変わる）",
    "notifications": "出来事の記録（参照のみ）",
    "fiscal": "財政の期間の締め（無い場合は締めない）",
    "fiscalPeriodMs": "財政の期間の長さ（1以上）",
    "economy": "経済の期間の締め（無い場合は締めない。期間の長さは EconomyPulse が持つ）",
    "education": "在学の台帳（無い場合は枠を同期しない）。予定の処理のあとに学校の枠を同期する"
  },
  "処理": [
    "目標の時刻まで、先頭の予定を順に取り出す",
    "予定の時刻の前に終わった財政と経済の期間を締めてから、その予定を処理する",
    "建物の完成は建物に渡して稼働にし、通知を残す",
    "到達は到達予約として扱う（通過は呼び出し側の判定に任せる）",
    "時計を目標の時刻まで進める"
  ],
  "副作用": { "時計": "進む", "queue": "予定を取り出す", "buildings": "完成で稼働になる", "notifications": "完成を記録する" },
  "エラー": { "IllegalArgumentException": "目標の時刻が現在時刻より前" },
  "補足": ["同じ時刻の出来事は、キューの安定順序どおりに処理する", "未知の内容の予定は無視する（内容は本Phaseでは整数のみ）"]
}
*/
final class WorldStepRunner(
    private val parts: WorldParts,
    private val notifications: NotificationLog,
    private val fiscal: FiscalPeriod?,
    private val fiscalPeriodMs: Long,
    private val economy: EconomyPulse? = null,
    private val education: EducationLedger? = null,
    private val arrivals: ResidentArrivals? = null,
) {
    init {
        // 財政の期間は1以上
        require(fiscalPeriodMs >= 1) { "財政の期間は 1 以上である必要があります: $fiscalPeriodMs" }
    }

    // 締め済みの財政の期間の数（時刻から決まるので保存しなくてよい）
    private var settledPeriods: Long = parts.clock.tick / fiscalPeriodMs

    // 締め済みの経済の期間の数（時刻から決まるので保存しなくてよい）
    private var settledEconomyPeriods: Long = parts.clock.tick / (economy?.periodMs ?: 1L)

    // 期の番号（締めた順）から、その期に受け入れた住民の人数への記録（問い合わせ専用の読み取りに使う）
    private val admittedPerPeriod: MutableMap<Long, Int> = mutableMapOf()

    /*
    {
      "責務": { "advanceTo": "目標の時刻まで、予定された出来事を処理して時計を進める" },
      "処理": [
        "目標が現在時刻以上か確かめる",
        "目標以前の先頭の予定を取り出して処理する（完成・到達）",
        "時計を目標まで進める"
      ],
      "引数": { "targetMs": "進める先の論理時刻" },
      "戻り値": { "processed": "処理した予定の数" },
      "副作用": { "時計": "進む", "queue": "予定を取り出す", "buildings": "完成で稼働に切り替える", "notifications": "完成を記録する" },
      "エラー": { "IllegalArgumentException": "目標が現在時刻より前" }
    }
    */
    fun advanceTo(targetMs: Long): Int {
        require(targetMs >= parts.clock.tick) { "時刻は逆行できません: ${parts.clock.tick} → $targetMs" }
        var processed = 0
        while (true) {
            val next = parts.queue.peekNext() ?: break
            if (next.scheduledAtMs > targetMs) break
            // 予定の時刻より前に来た財政の期間を締めてから、その予定を処理する
            settleUntil(next.scheduledAtMs)
            parts.clock.advanceTo(next.scheduledAtMs)
            handle(next)
            // 学校の完成で枠が増えるので、在学の台帳へ同期する（枠は稼働中の定員の合計）
            education?.updateSeats(SchoolSeats(parts.lifecycle).count())
            processed++
        }
        // 事象の外で始まった改修（閉鎖）も枠に反映するため、ループの後にも同期する
        education?.updateSeats(SchoolSeats(parts.lifecycle).count())
        settleUntil(targetMs)
        parts.clock.advanceTo(targetMs)
        return processed
    }

    /*
    {
      "責務": { "settleUntil": "時刻までに終わった財政と経済の期間を締める" },
      "処理": ["財政の期間を締める", "経済の期間を締める"],
      "引数": { "atMs": "時刻" },
      "副作用": { "treasury": "財政の期間ごとに反映する", "ledger": "経済の期間ごとに在庫が変わる" }
    }
    */
    private fun settleUntil(atMs: Long) {
        settleFiscalUntil(atMs)
        settleEconomyUntil(atMs)
    }

    /*
    {
      "責務": { "settleFiscalUntil": "時刻までに終わった財政の期間を、期間の数だけ締める" },
      "処理": [
        "時刻が含む期間の番号を求める",
        "締め済みより先の期間を一つずつ締める",
        "締めた期間ごとに受け入れた人数を記録する"
      ],
      "引数": { "atMs": "時刻" },
      "副作用": { "treasury": "期間ごとに税収と維持費を反映する", "admittedPerPeriod": "期ごとの受け入れた人数を記録する" }
    }
    */
    private fun settleFiscalUntil(atMs: Long) {
        val fiscalRunner = fiscal ?: return
        val due = atMs / fiscalPeriodMs
        // 締めていない期間をまとめて一度に締める（その間に建物の状態は変わらない）
        if (due > settledPeriods) {
            fiscalRunner.apply(due - settledPeriods)
            // 締めた期間ごとに、来る住民を受け入れ、受け入れた人数を記録する
            for (period in settledPeriods until due) {
                val admitted = arrivals?.admitForPeriod(period) ?: continue
                admittedPerPeriod[period] = admitted
            }
            settledPeriods = due
        }
    }

    /*
    {
      "責務": { "admittedByPeriod": "締めた期ごとに、受け入れた住民の人数を読む（問い合わせだけを行う）" },
      "処理": ["記録の写しを返す"],
      "戻り値": { "admitted": "期の番号から、その期に受け入れた人数への写し（期の番号は時刻から決まる、0 から）" },
      "副作用": { "なし": "問い合わせだけを行う（記録を変えない）" },
      "補足": ["住宅や雇用が無くて来なかった期も、0 として記録される（arrivals が無い時は空）"]
    }
    */
    fun admittedByPeriod(): Map<Long, Int> = admittedPerPeriod.toMap()

    /*
    {
      "責務": { "settleEconomyUntil": "時刻までに終わった経済の期間を、期間の数だけ締める" },
      "処理": ["経済が無ければ何もしない", "時刻が含む期間の番号を求める", "締め済みより先の期間を締める"],
      "引数": { "atMs": "時刻" },
      "副作用": { "ledger": "期間ごとに製造と補充で在庫が変わる" }
    }
    */
    private fun settleEconomyUntil(atMs: Long) {
        val pulse = economy ?: return
        val due = atMs / pulse.periodMs
        // 締めていない期間をまとめて締める（その間に建物の状態は変わらない）
        if (due > settledEconomyPeriods) {
            pulse.settle(due - settledEconomyPeriods)
            settledEconomyPeriods = due
        }
    }

    /*
    {
      "責務": { "handle": "一件の予定を、その種類に応じて処理する" },
      "処理": [
        "建物の完成なら建物を稼働にし、完成を通知する",
        "到達なら到達予約から取り出す",
        "それ以外は何もしない"
      ],
      "引数": { "event": "取り出し済みの予定" },
      "副作用": { "buildings": "稼働に切り替える", "notifications": "完成を記録する", "scheduler": "到達を取り出す" }
    }
    */
    private fun handle(event: ScheduledEvent) {
        when (event.payload) {
            is AbandonmentDue -> {
                parts.queue.popNext()
                if (parts.lifecycle.handleEvent(event)) {
                    notifications.record(event.scheduledAtMs, "建物 ${(event.payload as AbandonmentDue).building.raw} が放棄されました")
                }
            }
            is BuildingId -> {
                parts.queue.popNext()
                if (parts.lifecycle.handleEvent(event)) {
                    notifications.record(event.scheduledAtMs, "建物 ${(event.payload as BuildingId).raw} が完成しました")
                }
            }
            is EntityId -> {
                // 到達は予約表から外す（通過の判定は呼び出し側）
                parts.scheduler.popNextArrival()
            }
            else -> parts.queue.popNext()
        }
    }
}
