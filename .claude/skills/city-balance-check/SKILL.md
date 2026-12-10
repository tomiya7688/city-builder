---
name: city-balance-check
description: City Builder の経済・住民・建設のバランスを、設定値と計算で確かめ、外れ値・止まる遊び・支配的な戦略を見つける。バランス設定を変えた後や、遊びが止まるかを確かめる時に使う。
---

# City Balance Check

> 出典と許諾: このスキルは、Donchitos/Claude-Code-Game-Studios の `balance-check`（MIT License、Copyright (c) 2026 Donchitos）を、City Builder 向けに書き換えたもの。原文の方針（入力がなければ判定しない、目標と比べる、健全性の段階）を残し、City Builder の仕組みに合わせた。
> 原文: https://github.com/Donchitos/Claude-Code-Game-Studios/blob/main/.claude/skills/balance-check/SKILL.md

## 入力が無い時は判定しない

判定の前に、入力が揃っているかを確かめる。1 つでも無い項目は、その節を **`NOT ASSESSED — NO DATA`** にし、何が無いかを書く。推測で埋めない。すべて無い時は、全体の判定を `NOT ASSESSED` にする。

「見つからなかった」は、確かめた結果ではない。ファイルが読めなかったのか、本当に問題が無いのかを区別して書く。

## 入力

| 入力 | 場所 | 役割 |
| --- | --- | --- |
| 設定値 | `config/city-builder.balance.example`（実際の設定は `city-builder.balance`） | 目標の値の出どころ |
| 経済の仕組み | `process/src/main/kotlin/com/tomiya/citybuilder/process/`（`CityBalance.kt`、`DemandReport.kt`、`PopulationGrowth.kt`、`ResidentArrivals.kt`） | 収入と支出の流れ |
| 遊びの確認 | `ui/src/test/kotlin/com/tomiya/citybuilder/ui/DesignPlaythroughTest.kt` | 標準の開始手順の目標（10 秒以内の操業、残高が負にならない） |
| 設計の根拠 | `docs/`（経済、住民、GUI の設計書） | 意図した値の範囲 |

## 手順

### 1. 流れを数える
- **収入（faucet）**: 住民の税（`city.tax.perResident` × 住民数）、事業税（`city.tax.businessPerBuilding` × 建物数）。
- **支出（sink）**: 建設費（`city.build.cost`）、経済の購入と生産（`purchase.*`、`recipe.*`）。
- **住民の増え方**: 周期ごとの入居（`city.population.arrivalsPerPeriod`）と、雇用・空室の上限（`city.jobs.perBuilding`、住宅の容量）。

### 2. 目標と比べる
各値を、設計書や `DesignPlaythroughTest` の目標と比べる。目標が無い値は、外れ値とは判定せず「目標なし・判定せず」と書く。

確かめる式:
- 初期資金（`city.treasury.start`）で、最初の建設（`city.build.cost`）が何回できるか。
- 建設費は、住民の税で何周期で取り戻せるか。目安は、建設費を取り戻すのに、周期数が長すぎないこと（設計書の目標に従う）。
- 雇用（`city.jobs.perBuilding`）が、住宅の容量の合計より少ないと、住民は来ても働けない。逆に多すぎると、住民が足りず雇用が余る。

### 3. 止まる遊び・支配的な戦略を探す
- **止まる**: 住宅を置いても住民が来ない、雇用が無い、税が入らない、残高が増えずに建設できない。
- **支配的**: 一つの選択が、他のすべてより明らかに有利（例: 住宅より商業の方が常に得）。
- **収入の出口が無い**: 収入の流れに、対応する支出が無い。

### 4. 判定する

| 判定 | 条件 |
| --- | --- |
| CRITICAL ISSUES | 止まる遊び、支配的な戦略、支出の無い収入のどれか |
| CONCERNS | 目標から外れた値や、調整で直せる偏り（重大な問題は無い） |
| NOT ASSESSED | 入力が無い、または目標の無い値を判定できない |
| HEALTHY | すべての値が目標の範囲内で、止まる遊びも支配的な戦略も無い |

重大度は、最も悪い発見で決める（上から順に当てはめる）。

## 出力

```
## City Balance Check: [対象]

### 読んだ入力
- [ファイルの一覧]（無かったものは「無し」と明記）

### 判定: [NOT ASSESSED / HEALTHY / CONCERNS / CRITICAL ISSUES]

### 目標から外れた値
| 値 | 目標 | 実際 | 問題 |

### 支配的な戦略・止まる遊び
- [内容と、なぜ問題か]

### 目標なし（判定せず）
- [値]

### 推奨
| 優先度 | 問題 | 直し方 | 影響 |
```

## 直した後
- 変えた値は、設計書の数値と根拠を同じ作業で更新する（`design-doc` スキル）。
- `./gradlew :ui:test :process:test -q` を実行する。
- 数字の計算だけでは、遊びの手応え（待ち時間、退屈さ）は分からない。手応えは、実際に動かして人が確かめる。
- このスキルは判定を出すまでで、設定の書き換えは行わない。書き換えは、利用者が決めてから行う。
