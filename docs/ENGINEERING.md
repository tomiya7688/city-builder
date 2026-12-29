# city-builder のハーネス・ループ・グラフ整備

> 目的: AI エージェントと開発者が安全・高速に検証を回し、依存方向と完了条件を機械的に確かめるための共通基盤を定める。
> 状態: 運用中（検証コマンド・依存図・自動検査は実装済み）
> 最終確認日: 2026-12-29

## 1. ハーネス（環境・制約・検証）

| 項目 | 内容 |
| --- | --- |
| 高速検証コマンド | `python tools/verify.py --fast`（規約・リンク・軽量 Python テスト） |
| モジュール検証 | `python tools/verify.py --module <name> [--test '*Pattern*']`（境界・規約・対象モジュール試験） |
| 全体検証コマンド | `python tools/verify.py --full`（`./gradlew check` + 全 Python テスト） |
| JDK 21 | `E:\program_files\soft\IDE\compiler\jdk-21\*` または `JAVA_HOME` を `verify.py` が自動検出 |
| CI | `.github/workflows/build.yml`（3 OS）、`ci.yml`（UTF-8/JSON）、`tools-tests.yml`、`gui-checks.yml`、`uia-windows.yml` |
| 規約・境界の自動検査 | `build.gradle.kts` の `verifyModuleBoundaries` と `checkCodingRules`（`tools/check_rules.py`） |

## 2. ループ（反復・完了条件・停止）

作業ごとに次を決めてから反復する。

- **完了条件:** 対象モジュールの試験と `verify.py --fast`（マージ・プッシュ前は `--full` または `./gradlew check`）が成功し、必要な設計書が更新されている。
- **反復上限:** 同じ失敗が 2 回続いたら原因を 1 回で特定する。3 回目の同じ試行はしない。
- **繰り返す作業:** 2 回以上やる手順はスキル（`.claude/skills/`）またはスクリプト（`tools/`）にする。
- **禁止事項:** テストを削って通すこと、CI の迂回、仕様外の勝手な機能制限の追加は禁止。

## 3. グラフ（依存方向）

`build.gradle.kts` の `allowedProjectDependencies` で強制されるモジュール間の直接依存方向:

```mermaid
flowchart LR
  desktop --> ui
  desktop --> process
  desktop --> data
  desktop --> shared-contracts
  ui --> process
  ui --> shared-contracts
  process --> shared-contracts
  data --> shared-contracts
  benchmark --> process
  benchmark --> shared-contracts
  integration --> process
  integration --> data
  integration --> shared-contracts
```

- **UPD 原則:** `ui` は `data` に依存しない。`process` は `ui` と `data` に依存しない。
- **自動検査:** `./gradlew verifyModuleBoundaries`（`./gradlew check` に含まれる）が違反を検出してビルドを止める。

## 4. 現状と次の一手

| 項目 | 状態 |
| --- | --- |
| 検証コマンド（`tools/verify.py`） | 実装・動作確認済み |
| 依存方向の図 | 本書 §3 に記載済み |
| 依存方向の自動検査 | `verifyModuleBoundaries` / `checkCodingRules` で稼働中 |
