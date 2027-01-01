---
name: efficient-dev
description: City Builder で使用量と速度を最適化しながら、設計・実装・テスト・main への統合を連続で進める開発手順。
---

# 効率的な開発ワークフロー（City Builder）

目的: 無駄なトークン消費（巨大なログ貼り付け、不要な全体再ビルド、冗長な事務手続き）を抑え、アプリの不足機能を着実に実装して `main` へ統合する。

## 1. モデル配分とサブエージェント

- **Gemini を使う場合**: サブエージェントのモデル配分は **Helium 95% 以上** とする（既定は `inherit` または Helium 系）。
- 小さな調査（1〜2 回の検索・読込）は親で直接行い、サブエージェントの起動オーバーヘッドを省く。
- 独立した複数ファイルの調査や独立したモジュールの実装を並列化するときだけサブエージェントを使う。同じファイルを複数エージェントに編集させない。

## 1.5 品質を落とさずにトークンを減らす

根拠: 古いツール出力を減らすと、費用が約半分になり解決率は同等（[The Complexity Trap](https://arxiv.org/abs/2508.21433)）。実行の軌跡の無駄を除くと、入力が40〜60%減り性能は同等（[AgentDiet](https://arxiv.org/abs/2509.23586)）。費用の大半は、同じ内容を呼び出しのたびに読み直すキャッシュ読み取り。

- 出力は取り込む前に絞る。検証は `python3 tools/verify.py`（成功は1行、失敗は要点だけ）を使い、`./gradlew` を直接呼ばない。ファイルは必要な行だけ読み、読んだものは読み直さない。
- 呼び出しの回数を減らす。独立した調査と、編集から検証までの一続きは、1回にまとめる。
- 大きな調査だけをサブエージェントに出し、報告の長さを指定する（起動1回で10万トークン使うことがある）。
- 常時読み込むもの（CLAUDE.md、有効なプラグイン）を増やさない。無効にしたプラグインは `.claude/settings.json` の `enabledPlugins`。
- 効果は、1回目の呼び出しの大きさ（導入前 約86,000、2027-01-01）と、成果1件あたりのキャッシュ読み取りで確かめる（`token-shield:token-audit`）。

## 2. 作業の選定（常に価値のある不足機能から）

1. `.claude/cloud-rules/WORK_BACKLOG.json` の `done: false` 項目、`docs/IMPLEMENTATION_ROADMAP.md`、開いている GitHub Issue を確認する。
2. 依存関係が満たされている最重要項目を 1〜数件選ぶ。
3. 既存実装に改善点があればあわせて直す。ただし、**勝手なソフトへの制限（不自然な上限や機能の無効化）の追加は厳禁**。

## 3. 設計・実装・検証の高速ループ

1. **設計確認**: 対象機能に関連する設計書（`docs/`）だけを読む。実装に合わせて設計書も更新する。
2. **実装規約**:
   - UPD 境界（`ui` → `process` / `shared-contracts`、`ui` ↔ `data` 禁止）
   - 具象クラスは `final`、継承は `abstract`/`interface` のみ、オーバーロード禁止、ネスト 2 段まで
   - 宣言直前に日本語 JSON 風コメント
3. **段階的検証（速度優先）**:
   - 編集中: `python tools/verify.py --module <対象モジュール> --test '*対象*'`（数秒〜十数秒）
   - 機能完了時: `python tools/verify.py --fast` + 対象モジュール全テスト
   - `main` への統合・push 前: `python tools/verify.py --full`（`./gradlew check` を含む）
   - **Gradle が依存の取得で止まる場合（429 など、環境側の失敗）**: クラウドのコンテナでは、まず `mkdir -p ~/.gradle/init.d && cp tools/cloud/maven-mirror.gradle ~/.gradle/init.d/` で Maven Central の公式ミラーに向けて再実行する。それでも取れない時だけ、`python tools/verify.py --fast` と、変更箇所の文字列・境界の検査で確かめる。Gradle の検証は `tools/verify.py --module <対象>` を背景で再試行し、結果が出るまでその変更を「Gradle 未検証」と commit メッセージに書く。コードの失敗と取れないだけの失敗は混同しない。テストを飛ばして通すことはしない。
4. **コミット・反映**:
   - 検証が通ったら `main`（または作業ブランチ→マージ）に統合して `git push`。
   - 完了した項目は `WORK_BACKLOG.json` の `done` を `true` に更新する。
