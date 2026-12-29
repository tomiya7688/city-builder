# City Builder 設計書の目次

> 目的: 設計書の入口。読む人が、必要な文書を表から一つ選べるようにする。
> 状態: 設計（Phase 0 の実装と検証は完了、Phase 1 は途中）
> 最終確認日: 2026-12-04

## このページの使い方

- まず全体像を知る: [詳細設計書（CB-SDD）の目次](design/README.md) と [実装ロードマップ](IMPLEMENTATION_ROADMAP.md)
- ゲームの内容を変える: 下の「ゲーム内容」の表から該当行を選ぶ
- 実装の契約を確かめる: 下の「エンジンと実装」の表から選ぶ
- 判断の理由を知る: [設計判断](design/08_DECISIONS.md)（ADR と未確定事項）
- 検証と計測を見る: [検証計画](VALIDATION_PLAN.md)、[計測結果](PERFORMANCE_PHASE0.md)

## 正本と更新ルール

- 設計の正本は `docs/` の日本語の文書。英語版は置かない。
- 設計を変えたら、同じ作業で該当文書と、このページの「最終確認日」を直す（`python3 tools/check_docs.py docs` と `python3 tools/check_links.py` で検査する）。
- 実装と設計が食い違った場合は、同じ作業で設計書を直すか、ずれを本文に明記する。

## 全体設計

| 文書 | 何が分かるか |
| --- | --- |
| [要求と成功条件](design/01_REQUIREMENTS.md) | 目的、対象範囲、非機能の要求 |
| [構成（アーキテクチャ）](design/02_ARCHITECTURE.md) | モジュール、UPD の境界、責務の分け方 |
| [データ・ドメインモデル](design/03_DATA_MODEL.md) | ID、正規の状態、派生の索引 |
| [シミュレーションエンジン](design/04_SIMULATION_ENGINE.md) | 時刻、イベント、移動、境界判定、容量 |
| [都市機能の業務フロー](design/05_DOMAIN_WORKFLOWS.md) | 都市機能ごとの処理の流れ |
| [インターフェースと保存](design/06_INTERFACES_PERSISTENCE.md) | 外部契約、保存形式、障害からの回復 |
| [検証](design/07_VERIFICATION.md) | 受入の基準と試験の方法 |
| [判断記録と未確定事項](design/08_DECISIONS.md) | ADR、リスク、実測で決める項目 |

## ゲーム内容

| 機能 | 何が分かるか | 設計書 |
| --- | --- | --- |
| 完成版の遊び方 | 完成範囲、ゲームモード、進行 | [GAME_DESIGN](GAME_DESIGN.md) |
| 地形・道路・建設・ゾーニング | マップ、道路、区画、建物の成長 | [WORLD_CONSTRUCTION](WORLD_CONSTRUCTION.md) |
| 住民・経済・財政 | 住民と世帯、通勤、産業、税収 | [POPULATION_ECONOMY](POPULATION_ECONOMY.md) |
| 交通と公共交通 | 自動車、徒歩、バス、鉄道、物流 | [TRANSPORT_GAMEPLAY](TRANSPORT_GAMEPLAY.md) |
| 都市インフラ・公共サービス・環境 | 電力、上下水、医療、災害 | [CITY_SERVICES_ENVIRONMENT](CITY_SERVICES_ENVIRONMENT.md) |
| UI・操作・保存 | 建設 UI、情報レイヤー、保存 | [PLAYER_EXPERIENCE](PLAYER_EXPERIENCE.md) |
| コンテンツ・アンロック・シナリオ | 施設カタログ、5 本のシナリオ | [CONTENT_PROGRESSION](CONTENT_PROGRESSION.md) |
| バランス・性能・完成判定 | 数値、品質ゲート、E2E シナリオ | [GAME_BALANCE_RELEASE](GAME_BALANCE_RELEASE.md) |
| 遊びのバランス評価 | design_score の採点、現在の点数、止まる遊び、次に直す点 | [GAMEPLAY_BALANCE_REVIEW](GAMEPLAY_BALANCE_REVIEW.md) |
| 止まりの原因（記録から切り分け） | 住民が止まる原因を記録から切り分けた結果 | [GAMEPLAY_BALANCE_REVIEW](GAMEPLAY_BALANCE_REVIEW.md#止まりの原因記録から切り分け) |
| 定員と雇用の直し方の比較 | 住宅の定員と商業の雇用の直し方の選択肢と推奨 | [GAMEPLAY_BALANCE_REVIEW](GAMEPLAY_BALANCE_REVIEW.md#定員と雇用の直し方の比較) |
| 操作・表示・アクセシビリティ | CLI の操作、GUI の盤面、UIA、GPU のない環境、設定 | [OPERATION_ACCESSIBILITY](OPERATION_ACCESSIBILITY.md) |
| デザインの AI 判定の手法 | 画面のデザインを AI で判定する候補の比較と推奨 | [DESIGN_JUDGE_METHODS](DESIGN_JUDGE_METHODS.md) |
| 定量モデル | 人口・需要・供給・会計の計算式 | [QUANTITATIVE_MODEL](QUANTITATIVE_MODEL.md) |
| 機能とIssueの対応 | 全機能と正本の対応 | [DESIGN_TRACEABILITY](DESIGN_TRACEABILITY.md) |

## エンジンと実装

| 機能 | 何が分かるか | 設計書 |
| --- | --- | --- |
| ランタイムの実行契約 | ID 集団、時刻、イベント、整合性 | [RUNTIME_PROTOCOL](RUNTIME_PROTOCOL.md) |
| 共通の実装仕様 | 共通モデル、State とイベント | [IMPLEMENTATION_SPEC](IMPLEMENTATION_SPEC.md) |
| 状態とイベントの一覧 | 交通・住民・施設の遷移 | [STATE_EVENT_CATALOG](STATE_EVENT_CATALOG.md) |
| 交通の縦断仕様 | 横断歩道、競合、経路と閉鎖 | [TRAFFIC_VERTICAL_SLICE](TRAFFIC_VERTICAL_SLICE.md) |
| 都市システムの統合 | 電力・水・税などの共有率と状態変化 | [DOMAIN_INTEGRATION](DOMAIN_INTEGRATION.md) |
| 技術構成 | Java 21、Kotlin、Gradle、libGDX | [TECH_STACK](TECH_STACK.md) |
| 3D の都市描画 | 斜め俯瞰 3D への移行、座標、段階と完了の条件 | [CITY_3D_RENDERING](CITY_3D_RENDERING.md) |
| JVM のコンポーネント設計 | 責務、モジュール、API 契約 | [JVM_COMPONENT_DESIGN](JVM_COMPONENT_DESIGN.md) |
| コーディング規約 | 継承、オーバーロード、final、UPD、検査 | [CODING_RULES](CODING_RULES.md) |
| シミュレーション設計（概要） | 集団とイベントの考え方 | [SIMULATION_DESIGN](SIMULATION_DESIGN.md) |

## 進め方と検証

| 文書 | 何が分かるか |
| --- | --- |
| [実装ロードマップ](IMPLEMENTATION_ROADMAP.md) | Phase 0〜3、依存関係、各段階の状況 |
| [ハーネス・ループ・グラフ整備](ENGINEERING.md) | 検証コマンド、完了条件、モジュール依存図 |
| [検証計画](VALIDATION_PLAN.md) | Phase 0 の受入（C01〜C10）と実施状況 |
| [計測結果](PERFORMANCE_PHASE0.md) | 逐次と共有の比較、分岐と失効の計測 |

## 判断記録

- [設計判断（ADR）と未確定事項](design/08_DECISIONS.md)
- [詳細設計書（CB-SDD）の目次](design/README.md)

## テンプレート

- [仕様駆動テンプレート](templates/spec-driven/README.md) — 要件・設計・作業計画・不具合の文書の雛形
