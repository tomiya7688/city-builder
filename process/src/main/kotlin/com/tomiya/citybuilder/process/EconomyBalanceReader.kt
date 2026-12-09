package com.tomiya.citybuilder.process

/*
{
  "責務": { "EconomyBalanceReader": "経済のバランスの設定（key=value の文字列）を読み、EconomyBalance にする。未知・重複・欠落・不正な値を拒否する" },
  "処理": [
    "行ごとに空行と # の注釈を除く",
    "key=value に分け、重複を拒否する",
    "必須の数値を取り、製造の式と購買の量を組み立てる",
    "不要なキー（未知のキー）が残れば拒否する"
  ],
  "副作用": "なし（文字列を読むだけ）",
  "エラー": { "IllegalArgumentException": "形式が不正、キーが未知・重複・欠落、数値が不正、商品名が不明" },
  "補足": [
    "既定値は持たない（POPULATION_ECONOMY §4.5）。値は設定の文字列から必ず読む",
    "購買の量は全商品を要求する（PurchaseQuantities の検査に合わせる）"
  ]
}
*/
final class EconomyBalanceReader private constructor(private val values: Map<String, String>) {

    /*
    {
      "責務": { "EconomyBalanceReader.companion": "文字列から EconomyBalance を読む入口" }
    }
    */
    companion object {
        /*
        {
          "責務": { "parse": "設定の文字列を読み、EconomyBalance を返す" },
          "引数": { "text": "key=value の行を並べた設定の文字列" },
          "戻り値": { "balance": "読み取った経済のバランス" },
          "エラー": { "IllegalArgumentException": "形式が不正、キーが未知・重複・欠落、数値が不正" }
        }
        */
        fun parse(text: String): EconomyBalance = EconomyBalanceReader(readPairs(text)).build()

        /*
        {
          "責務": { "readPairs": "設定の文字列を key → value の対応にする（重複を拒否する）" },
          "処理": ["行を見て、空行と # の注釈を除く", "= で分け、キーが重複すれば拒否する"],
          "引数": { "text": "設定の文字列" },
          "戻り値": { "pairs": "キーと値の対応" },
          "エラー": { "IllegalArgumentException": "= が無い、キーが空、キーが重複" }
        }
        */
        private fun readPairs(text: String): Map<String, String> {
            val pairs = LinkedHashMap<String, String>()
            for ((index, raw) in text.lines().withIndex()) {
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#")) continue
                val eq = line.indexOf('=')
                require(eq > 0) { "${index + 1} 行目は key=value の形にしてください: $line" }
                val key = line.substring(0, eq).trim()
                val value = line.substring(eq + 1).trim()
                require(!pairs.containsKey(key)) { "キーが重複しています: $key" }
                pairs[key] = value
            }
            return pairs
        }
    }

    /*
    {
      "責務": { "build": "読んだ値から EconomyBalance を組み立て、使われなかったキーが無いか確かめる" },
      "処理": [
        "期間・枠の数値を読む",
        "購買の量を商品ごとに読む",
        "製造の式を読む",
        "読まれなかったキーが残れば拒否する"
      ],
      "戻り値": { "balance": "組み立てた経済のバランス" },
      "エラー": { "IllegalArgumentException": "必須のキーが無い、数値が不正、未知のキーが残る" }
    }
    */
    private fun build(): EconomyBalance {
        val used = HashSet<String>()
        val periodMs = longOf("economy.periodMs", used)
        val storeSlot = longOf("store.slotUnits", used)
        val productionSlot = longOf("production.slotUnits", used)
        val quantities = GoodCategory.entries.associateWith { good ->
            longOf("purchase.${good.name}", used)
        }
        val recipes = values.keys.filter { it.startsWith("recipe.") }.map { key ->
            recipeOf(key, used)
        }
        val unknown = values.keys - used
        require(unknown.isEmpty()) { "未知のキーがあります: ${unknown.sorted().joinToString(", ")}" }
        return EconomyBalance(
            periodMs = periodMs,
            storeSlotUnits = storeSlot,
            productionSlotUnits = productionSlot,
            purchaseQuantities = PurchaseQuantities(quantities),
            recipes = recipes,
        )
    }

    /*
    {
      "責務": { "longOf": "必須のキーの数値を読み、使ったとして記録する" },
      "引数": { "key": "キー", "used": "使ったキーの集合（更新する）" },
      "戻り値": { "value": "数値" },
      "エラー": { "IllegalArgumentException": "キーが無い、数値でない、負" }
    }
    */
    private fun longOf(key: String, used: MutableSet<String>): Long {
        val text = values[key] ?: throw IllegalArgumentException("必須のキーがありません: $key")
        used.add(key)
        val value = text.toLongOrNull() ?: throw IllegalArgumentException("数値ではありません: $key=$text")
        require(value >= 0L) { "値は 0 以上である必要があります: $key=$value" }
        return value
    }

    /*
    {
      "責務": { "recipeOf": "recipe.<原料>.<製品>=数 の一行を製造の式にする" },
      "処理": ["キーから原料と製品の商品名を読む", "数を読んで式にする（原料と製品が同じなら拒否される）"],
      "引数": { "key": "recipe.<原料>.<製品> の形のキー", "used": "使ったキーの集合（更新する）" },
      "戻り値": { "recipe": "製造の式" },
      "エラー": { "IllegalArgumentException": "形式が不正、商品名が不明、数値が不正" }
    }
    */
    private fun recipeOf(key: String, used: MutableSet<String>): ProductionRecipe {
        val parts = key.split('.')
        require(parts.size == 3) { "製造の式のキーは recipe.<原料>.<製品> の形にしてください: $key" }
        val input = goodOf(parts[1])
        val output = goodOf(parts[2])
        val per = longOf(key, used)
        require(per >= 1L) { "製造の式の数は 1 以上である必要があります: $key" }
        return ProductionRecipe(input, output, per)
    }

    /*
    {
      "責務": { "goodOf": "商品名の文字列を商品の区分にする" },
      "引数": { "name": "商品名（GoodCategory の名前）" },
      "戻り値": { "good": "商品の区分" },
      "エラー": { "IllegalArgumentException": "商品名が不明" }
    }
    */
    private fun goodOf(name: String): GoodCategory =
        GoodCategory.entries.firstOrNull { it.name == name }
            ?: throw IllegalArgumentException("商品名が不明です: $name")
}
