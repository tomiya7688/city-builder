package com.tomiya.citybuilder.process

/*
{
  "責務": { "CommandResult": "プレイヤーの操作の結果（成功、または拒否の理由）を表す" },
  "フィールド": {
    "ok": "成功したらtrue",
    "reason": "拒否の理由（成功なら空）"
  },
  "処理": ["値を保持する"],
  "補足": ["UIは拒否の理由をそのまま表示する（無言で拒否しない、WORLD_CONSTRUCTION §建設操作）"]
}
*/
final data class CommandResult(val ok: Boolean, val reason: String) {
    companion object {
        /*
        {
          "責務": { "success": "成功の結果を作る" },
          "処理": ["理由を空にして成功を返す"],
          "戻り値": { "result": "成功の結果" }
        }
        */
        fun success(): CommandResult = CommandResult(true, "")

        /*
        {
          "責務": { "rejected": "拒否の結果を理由つきで作る" },
          "処理": ["理由を入れて拒否を返す"],
          "引数": { "reason": "拒否の理由" },
          "戻り値": { "result": "拒否の結果" }
        }
        */
        fun rejected(reason: String): CommandResult = CommandResult(false, reason)
    }
}
