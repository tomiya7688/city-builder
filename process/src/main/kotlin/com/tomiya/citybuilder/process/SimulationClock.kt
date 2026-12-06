package com.tomiya.citybuilder.process

/*
{
  "責務": { "SimulationClock": "シミュレーションの論理時刻(tick)を単調増加だけで進める" },
  "フィールド": { "currentTick": "現在の論理時刻。巻き戻らない" },
  "処理": ["現在時刻を初期値で設定する", "指定時刻へ進める", "逆行を拒否する"],
  "副作用": { "currentTick": "advanceTo成功時に指定時刻へ更新する" },
  "エラー": { "IllegalArgumentException": "指定時刻が現在時刻より前である" },
  "補足": ["描画の時刻とは独立した論理時刻", "UIから直接書き換えさせない"]
}
*/
final class SimulationClock(startTick: Long = 0L) {
    // 論理時刻の現在値。外部からは読み取りのみ許可する
    private var currentTick: Long = startTick.also {
        require(it >= 0) { "開始時刻は 0 以上である必要があります: $it" }
    }

    /*
    {
      "責務": { "currentTick": "現在の論理時刻を読み取り専用で返す" },
      "処理": ["保持している値を返す"],
      "戻り値": { "tick": "現在の論理時刻" }
    }
    */
    val tick: Long
        get() = currentTick

    /*
    {
      "責務": { "advanceTo": "論理時刻を指定時刻まで進める" },
      "処理": ["指定時刻が現在時刻以上か検査する", "論理時刻を指定時刻へ更新する"],
      "引数": { "targetTick": "進める先の論理時刻" },
      "副作用": { "currentTick": "targetTickへ更新する" },
      "エラー": { "IllegalArgumentException": "targetTickが現在時刻より小さい" }
    }
    */
    fun advanceTo(targetTick: Long) {
        // 逆行させると遷移の前後関係が崩れるため拒否する
        require(targetTick >= currentTick) {
            "時刻は逆行できません: current=$currentTick target=$targetTick"
        }
        currentTick = targetTick
    }
}
