package com.tomiya.citybuilder.process

/*
{
  "責務": { "Treasury": "都市の資金残高を保持し、支出は残高を超えないように守る" },
  "フィールド": { "balance": "現在の残高（0以上、非公開）" },
  "処理": ["残高を返す", "収入を加える", "支出を残高の範囲で引く"],
  "副作用": { "balance": "収入・支出で変わる" },
  "エラー": {
    "IllegalArgumentException": "初期残高が負、金額が負、残高を超える支出"
  },
  "補足": ["税収・維持費の計算は後続（バランスデータから渡す）", "負債は作らない（支出は残高を超えない）"]
}
*/
final class Treasury(initialBalance: Long) {
    // 現在の残高
    private var balance: Long = initialBalance

    init {
        // 残高は負にならない
        require(initialBalance >= 0) { "初期残高は 0 以上である必要があります: $initialBalance" }
    }

    /*
    {
      "責務": { "balance": "現在の残高を返す" },
      "処理": ["残高を返す"],
      "戻り値": { "balance": "残高" }
    }
    */
    fun balance(): Long = balance

    /*
    {
      "責務": { "earn": "収入を加える" },
      "処理": ["金額が負でないか調べる", "残高に加える"],
      "引数": { "amount": "収入の金額（0以上）" },
      "副作用": { "balance": "増える" },
      "エラー": { "IllegalArgumentException": "金額が負" }
    }
    */
    fun earn(amount: Long) {
        require(amount >= 0) { "収入は 0 以上である必要があります: $amount" }
        balance += amount
    }

    /*
    {
      "責務": { "spend": "残高の範囲で支出する" },
      "処理": ["金額が負でないか調べる", "残高が足りるか調べる", "残高から引く"],
      "引数": { "amount": "支出の金額（0以上）" },
      "副作用": { "balance": "減る" },
      "エラー": { "IllegalArgumentException": "金額が負、または残高が足りない（何も変えない）" }
    }
    */
    /*
    {
      "責務": { "charge": "維持費を残高の範囲で引く。残高が足りなければ残高まで引き、借金にしない" },
      "処理": ["金額が負でないか調べる", "残高と金額の小さい方を引く", "実際に引いた額を返す"],
      "引数": { "amount": "維持費の金額（0以上）" },
      "戻り値": { "Long": "実際に引いた額（0以上、金額以下）" },
      "副作用": { "balance": "減る（0まで）" },
      "エラー": { "IllegalArgumentException": "金額が負" }
    }
    */
    fun charge(amount: Long): Long {
        require(amount >= 0) { "維持費は 0 以上である必要があります: $amount" }
        val taken = minOf(amount, balance)
        balance -= taken
        return taken
    }

    /*
    {
      "責務": { "spend": "残高の範囲で支出する" },
      "処理": ["金額が負でないか調べる", "残高が足りるか調べる", "残高から引く"],
      "引数": { "amount": "支出の金額（0以上）" },
      "副作用": { "balance": "減る" },
      "エラー": { "IllegalArgumentException": "金額が負、または残高が足りない（何も変えない）" }
    }
    */
    fun spend(amount: Long) {
        require(amount >= 0) { "支出は 0 以上である必要があります: $amount" }
        require(balance >= amount) { "資金が足りません（残高 $balance、必要 $amount）" }
        balance -= amount
    }
}
