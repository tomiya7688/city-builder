package com.tomiya.citybuilder.data

import com.tomiya.citybuilder.shared.EntityRecord
import com.tomiya.citybuilder.shared.EventRecord
import com.tomiya.citybuilder.shared.WorldSnapshot
import java.util.zip.CRC32

/*
{
  "責務": { "WorldSnapshotCodec": "保存用の値をテキストの保存形式へ変換し、読み戻して検査する" },
  "フィールド": {
    "FORMAT_VERSION": "この形式の版番号（1）",
    "MAGIC": "ファイル先頭の識別語"
  },
  "処理": [
    "ヘッダー・各行・チェックサムを書き出す",
    "版・行の形式・件数・チェックサムを検査して読み戻す"
  ],
  "副作用": {},
  "エラー": { "IllegalArgumentException": "版が違う、行が壊れている、チェックサムが一致しない" },
  "補足": ["Processの規則は持たない（形式変換だけ）", "CRCは偶発的な破損の検知であり、改ざん対策ではない"]
}
*/
final class WorldSnapshotCodec {

    /*
    {
      "責務": { "encode": "保存用の値をテキストにする" },
      "処理": ["本体の行を順に書く", "本体のCRC32を末尾に付ける"],
      "引数": { "snapshot": "保存する値", "worldId": "ワールドの識別子（空でない）" },
      "戻り値": { "text": "保存形式のテキスト" },
      "エラー": { "IllegalArgumentException": "worldIdが空" }
    }
    */
    fun encode(snapshot: WorldSnapshot, worldId: String): String {
        // ワールドIDは SaveHeader の検査を通す
        SaveHeader(FORMAT_VERSION, worldId)
        val body = StringBuilder()
        body.append("$MAGIC $FORMAT_VERSION $worldId\n")
        body.append("TICK ${snapshot.tick}\n")
        body.append("NEXT ${snapshot.nextSequence}\n")
        body.append("INSTANT ${snapshot.instantPopCount}\n")
        body.append(snapshot.lastPopped?.let { "LAST ${eventLine(it)}\n" } ?: "LAST NONE\n")
        snapshot.entities.forEach { body.append("ENTITY ${it.id} ${it.segmentId} ${it.nextBoundaryId} ${it.travelModelRevision}\n") }
        snapshot.events.forEach { body.append("EVENT ${eventLine(it)}\n") }
        body.append("END\n")
        val crc = crcOf(body.toString())
        return body.toString() + "CRC $crc\n"
    }

    /*
    {
      "責務": { "decode": "テキストから保存用の値を読み戻し、整合を検査する" },
      "処理": [
        "末尾のCRCと本体を照合する",
        "版と識別語を検査する",
        "各行を解析し、件数と並びを検査する"
      ],
      "引数": { "text": "保存形式のテキスト" },
      "戻り値": { "snapshot": "読み戻した値" },
      "エラー": { "IllegalArgumentException": "CRC不一致、未知の版、行の形式不正、件数の不一致" }
    }
    */
    fun decode(text: String): WorldSnapshot {
        val lines = verifiedBodyLines(text)
        checkHeader(lines.first())

        var tick: Long? = null
        var next: Long? = null
        var instant: Int? = null
        var last: EventRecord? = null
        var lastSeen = false
        val entities = mutableListOf<EntityRecord>()
        val events = mutableListOf<EventRecord>()
        var ended = false
        lines.drop(1).forEach { line ->
            val parts = line.split(" ")
            when (parts[0]) {
                "TICK" -> tick = parts[1].toLong()
                "NEXT" -> next = parts[1].toLong()
                "INSTANT" -> instant = parts[1].toInt()
                "LAST" -> { lastSeen = true; last = if (parts[1] == "NONE") null else parseEvent(parts.drop(1)) }
                "ENTITY" -> entities.add(EntityRecord(parts[1].toLong(), parts[2].toLong(), parts[3].toLong(), parts[4].toLong()))
                "EVENT" -> events.add(parseEvent(parts.drop(1)))
                "END" -> ended = true
                else -> throw IllegalArgumentException("未知の行です: ${parts[0]}")
            }
        }
        require(ended) { "終端がありません" }
        require(lastSeen && tick != null && next != null && instant != null) { "必須の行が不足しています" }
        return WorldSnapshot(tick!!, entities, next!!, last, instant!!, events)
    }

    /*
    {
      "責務": { "verifiedBodyLines": "末尾のCRCを照合し、本体の行（空行を除く）を返す" },
      "処理": ["CRCの行を探す", "本体を切り出す", "本体のCRCと一致するか照合する", "空行を除いて行に分ける"],
      "引数": { "text": "保存形式のテキスト" },
      "戻り値": { "lines": "本体の行（先頭がヘッダー）" },
      "エラー": { "IllegalArgumentException": "CRCの行が無い、またはCRCが一致しない" }
    }
    */
    private fun verifiedBodyLines(text: String): List<String> {
        val crcLine = text.lineSequence().lastOrNull { it.startsWith("CRC ") }
            ?: throw IllegalArgumentException("CRCが見つかりません")
        val body = text.substring(0, text.lastIndexOf("CRC "))
        // 偶発的な破損を、解析の前に検出する
        require(crcLine.removePrefix("CRC ").trim() == crcOf(body)) { "保存データが壊れています（CRC不一致）" }
        return body.lines().filter { it.isNotEmpty() }
    }

    /*
    {
      "責務": { "checkHeader": "先頭行の識別語・形式版・ワールドIDを検査する" },
      "処理": ["先頭行を空白で分ける", "識別語を確かめる", "形式版を確かめる", "ワールドIDを SaveHeader で検査する"],
      "引数": { "line": "ヘッダーの行" },
      "エラー": { "IllegalArgumentException": "ヘッダーの形式、識別語、版、ワールドIDが不正" }
    }
    */
    private fun checkHeader(line: String) {
        val header = line.split(" ", limit = 3)
        require(header.size == 3 && header[0] == MAGIC) { "保存形式の識別子が違います" }
        require(header[1] == FORMAT_VERSION.toString()) { "未対応の形式版です: ${header[1]}" }
        SaveHeader(FORMAT_VERSION, header[2])
    }

    // イベントを一行の文字列にする
    private fun eventLine(event: EventRecord): String =
        "${event.scheduledAtMs} ${event.microRound} ${event.phaseOrder} ${event.stableSequence} ${event.payload}"

    // 分割された値からイベントを読む（件数と形式を検査する）
    private fun parseEvent(parts: List<String>): EventRecord {
        require(parts.size == 5) { "イベントの項目数が違います" }
        return EventRecord(parts[0].toLong(), parts[1].toInt(), parts[2].toInt(), parts[3].toLong(), parts[4].toLong())
    }

    // 本体のCRC32を10進の文字列で返す
    private fun crcOf(body: String): String {
        val crc = CRC32()
        crc.update(body.toByteArray(Charsets.UTF_8))
        return crc.value.toString()
    }

    companion object {
        // この形式の版番号。形式を変えたら上げる
        const val FORMAT_VERSION = 1
        // ファイル先頭の識別語
        const val MAGIC = "CBSAVE"
    }
}
