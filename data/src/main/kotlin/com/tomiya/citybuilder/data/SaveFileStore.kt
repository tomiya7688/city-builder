package com.tomiya.citybuilder.data

import com.tomiya.citybuilder.shared.WorldSnapshot
import java.nio.channels.FileChannel
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

/*
{
  "責務": { "SaveFileStore": "セーブ枠のファイルを、旧データを壊さずに書き、検証してから読み込む" },
  "フィールド": {
    "directory": "セーブを置くフォルダ",
    "codec": "保存形式の変換（WorldSnapshotCodec）",
    "afterWrite": "一時ファイルを書いた直後に呼ばれる検査用の割り込み点（既定は何もしない）"
  },
  "処理": [
    "一時ファイルへ書き、fsyncで確定する",
    "一時ファイルを読み戻して保存前の値と一致するか確かめる",
    "既存のセーブをバックアップへ複製する",
    "原子的な置換で一時ファイルを本体へ移す",
    "読込では形式とチェックサムを検証してから値を返す"
  ],
  "副作用": { "ファイルシステム": "セーブ枠・バックアップ・一時ファイルを作成・置換する" },
  "エラー": {
    "IllegalArgumentException": "枠名が不正、または保存データが壊れている・形式が違う",
    "IllegalStateException": "原子的な置換が使えない、またはバックアップ・検証に失敗（旧データは残る）",
    "NoSuchFileException": "読み込む枠が存在しない"
  },
  "補足": [
    "一時ファイルは本体と同じフォルダに作る（同じファイルシステムでないと原子的に置換できない）",
    "失敗時は一時ファイルを消し、本体とバックアップを壊さない"
  ]
}
*/
final class SaveFileStore(
    private val directory: Path,
    private val afterWrite: (Path) -> Unit = {},
) {
    private val codec = WorldSnapshotCodec()

    /*
    {
      "責務": { "save": "保存値を枠へ安全に書く。成功したときだけ本体が新しくなる" },
      "処理": [
        "枠名を検査し、フォルダを用意する",
        "一時ファイルへ書き、fsyncで確定する",
        "割り込み点を呼ぶ",
        "一時ファイルを読み戻して保存前の値と一致するか確かめる",
        "既存の本体をバックアップへ複製する",
        "原子的な置換で本体へ移す"
      ],
      "引数": {
        "slot": "セーブ枠の名前（英数字・ハイフン・アンダースコアのみ、1〜32文字）",
        "snapshot": "保存する値",
        "worldId": "ワールドの識別子"
      },
      "副作用": { "ファイルシステム": "一時ファイル、バックアップ、本体を書く。失敗時は一時ファイルを消す" },
      "エラー": {
        "IllegalArgumentException": "枠名が不正、またはワールドIDが空",
        "IllegalStateException": "検証・バックアップ・原子的な置換のいずれかに失敗（旧データは残る）"
      }
    }
    */
    fun save(slot: String, snapshot: WorldSnapshot, worldId: String) {
        val target = slotPath(slot)
        val text = codec.encode(snapshot, worldId)
        Files.createDirectories(directory)
        val temp = Files.createTempFile(directory, "$slot.", ".tmp")
        var committed = false
        try {
            writeAndSync(temp, text)
            afterWrite(temp)
            // 書いた内容を読み戻し、保存前の値と一致するか確かめる
            check(codec.decode(Files.readString(temp, StandardCharsets.UTF_8)) == snapshot) {
                "保存データの読み戻しが一致しません"
            }
            backupIfPresent(target, slot)
            replaceAtomically(temp, target)
            committed = true
        } finally {
            // 成功していなければ一時ファイルを消し、本体は触らない
            if (!committed) Files.deleteIfExists(temp)
        }
    }

    /*
    {
      "責務": { "load": "枠から保存値を読み、形式とチェックサムを検証して返す" },
      "処理": ["枠名を検査する", "本体を読む", "保存形式として読み戻す（CRC・版・行の検査）"],
      "引数": { "slot": "セーブ枠の名前" },
      "戻り値": { "snapshot": "検証を通過した保存値" },
      "エラー": {
        "IllegalArgumentException": "枠名が不正、または保存データが壊れている",
        "NoSuchFileException": "枠が存在しない"
      },
      "副作用": {}
    }
    */
    fun load(slot: String): WorldSnapshot {
        val source = slotPath(slot)
        return codec.decode(Files.readString(source, StandardCharsets.UTF_8))
    }

    /*
    {
      "責務": { "slotPath": "枠名から本体のパスを作り、不正な枠名を拒否する" },
      "処理": ["枠名の形式を検査する", "フォルダに拡張子を付けたパスを返す"],
      "引数": { "slot": "セーブ枠の名前" },
      "戻り値": { "path": "本体のファイルパス" },
      "エラー": { "IllegalArgumentException": "枠名がパス区切りや不正な文字を含む" }
    }
    */
    private fun slotPath(slot: String): Path {
        // フォルダの外へ出るような名前を拒否する
        require(SLOT_PATTERN.matches(slot)) { "枠名が不正です: $slot" }
        return directory.resolve("$slot$EXTENSION")
    }

    /*
    {
      "責務": { "writeAndSync": "一時ファイルへ書き、ディスクへ確実に出す" },
      "処理": ["ファイルを新規に開いて書く", "チャネルを強制的に同期する"],
      "引数": { "path": "書く一時ファイル", "text": "書く内容" },
      "副作用": { "ファイルシステム": "内容を書き、同期する" }
    }
    */
    private fun writeAndSync(path: Path, text: String) {
        Files.newByteChannel(path, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING).use { channel ->
            channel.write(java.nio.ByteBuffer.wrap(text.toByteArray(StandardCharsets.UTF_8)))
            // ディスクへ出してから次へ進む（電源断でも一時ファイルの内容を失わないため）
            (channel as? FileChannel)?.force(true)
        }
    }

    /*
    {
      "責務": { "backupIfPresent": "既存の本体をバックアップへ複製する（無ければ何もしない）" },
      "処理": ["本体があるか確かめる", "バックアップへ上書きで複製する"],
      "引数": { "target": "本体のパス", "slot": "枠名（バックアップの名前に使う）" },
      "副作用": { "ファイルシステム": "バックアップを作り直す" },
      "エラー": { "IllegalStateException": "バックアップの複製に失敗（呼び出し側が保存を中止する）" }
    }
    */
    private fun backupIfPresent(target: Path, slot: String) {
        if (!Files.exists(target)) return
        val backup = directory.resolve("$slot$BACKUP_EXTENSION")
        try {
            Files.copy(target, backup, StandardCopyOption.REPLACE_EXISTING)
        } catch (failure: java.io.IOException) {
            throw IllegalStateException("バックアップを作れないため保存を中止しました", failure)
        }
    }

    /*
    {
      "責務": { "replaceAtomically": "一時ファイルを本体へ原子的に移す（使えない環境では失敗させる）" },
      "処理": ["原子的な置換で移す", "原子的な置換が使えなければ失敗にする"],
      "引数": { "temp": "移す一時ファイル", "target": "置き換える本体" },
      "副作用": { "ファイルシステム": "本体を新しい内容で置き換える" },
      "エラー": { "IllegalStateException": "原子的な置換が使えない（本体は変わらない）" }
    }
    */
    private fun replaceAtomically(temp: Path, target: Path) {
        try {
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (unsupported: java.nio.file.AtomicMoveNotSupportedException) {
            throw IllegalStateException("原子的な置換が使えない環境のため保存を中止しました", unsupported)
        }
    }

    companion object {
        // 枠名として許す文字（パス区切りや「..」を含めない）
        private val SLOT_PATTERN = Regex("[A-Za-z0-9_-]{1,32}")
        private const val EXTENSION = ".citysave"
        private const val BACKUP_EXTENSION = ".citysave.bak"
    }
}
