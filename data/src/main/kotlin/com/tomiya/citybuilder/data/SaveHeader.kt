package com.tomiya.citybuilder.data

/*
{
  "責務": { "SaveHeader": "セーブデータ先頭のバージョンとワールドIDを保持する値" },
  "フィールド": {
    "formatVersion": "セーブ形式のバージョン番号（1以上）",
    "worldId": "ワールドを識別する空でない文字列"
  },
  "処理": ["形式バージョンを検査する", "ワールドIDを検査する", "値を保持する"],
  "エラー": {
    "IllegalArgumentException": "formatVersionが1未満、またはworldIdが空"
  },
  "補足": ["実際のセーブ読み書きは後続のPhaseで実装する", "Dataはゲームルールを判断しない"]
}
*/
final class SaveHeader(
    val formatVersion: Int,
    val worldId: String,
) {
    init {
        // 形式バージョンは1から始まる。0以下は読み込み対象外として拒否する
        require(formatVersion >= 1) { "formatVersion は 1 以上である必要があります: $formatVersion" }
        // 空のIDでは保存先の識別ができないため拒否する
        require(worldId.isNotBlank()) { "worldId は空であってはなりません" }
        // 保存の一行目に入るため、改行・制御文字・前後の空白を許さない
        require(worldId.none { it.isISOControl() } && worldId == worldId.trim()) { "worldId に使えない文字があります" }
    }
}
