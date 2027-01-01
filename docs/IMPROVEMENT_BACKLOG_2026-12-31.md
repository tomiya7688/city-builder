# 実装状況に基づく改善バックログ — 2026-12-31

> **状態: 改善提案（未実装・未検証）**。対象は `main`。既存の詳細設計・Issueと重複させず、仕様差分・安全性・プレイヤー体験に直結する改善を追跡する。

## 調査した既存資料

- [実装ロードマップ](IMPLEMENTATION_ROADMAP.md): 2026-12-04時点の実装状況として、道路/敷地、区画、建物、住宅需要、人口、財政期間、物流、セーブ、文字UIの部分実装が記録されている。現在のコードが同じ状態とは限らないため、各Issue着手時にコードとテストを再確認する。
- [プレイヤー体験](PLAYER_EXPERIENCE.md): 建設プレビュー、操作契約、情報レイヤー、セーブの期待動作。
- [交通仕様](TRANSPORT_GAMEPLAY.md): 経路失効、境界進入、待機/容量、公共交通の共通モデル。
- [詳細設計書](design/README.md): API、正規State、保存、試験の受入契約。
- [機能提案 第1回](FEATURE_PROPOSALS_2026-12.md)・[第2回](FEATURE_PROPOSALS_2026-12_PART2.md): 追加機能15件。今回の改善はこれらの再提案ではない。

## 今回の改善Issue

| Issue | 問題/改善 | 優先 | 既存Issueとの境界 |
| --- | --- | --- | --- |
| [#128](https://github.com/tomiya7688/city-builder/issues/128) | 世帯・待機購読・乱数・ネットワークを含む保存/復元の網羅性 | P1 | #59/#89の保存実装を補完 |
| [#129](https://github.com/tomiya7688/city-builder/issues/129) | 住宅需要の在庫/フローと端数繰越、世帯分離 | P1 | #18/#44の定量モデル実装 |
| [#130](https://github.com/tomiya7688/city-builder/issues/130) | 建設と支払いの原子的コミット・再送冪等性 | P1 | #55/#48/#110の共通確定契約 |
| [#131](https://github.com/tomiya7688/city-builder/issues/131) | 道路更新による経路/接道/供給の局所失効 | P1 | #22/#63と各インフラを接続 |
| [#132](https://github.com/tomiya7688/city-builder/issues/132) | 文字/3D UIの同一コマンド・エラー契約 | P1 | #95〜#98と#55/#73を統合 |
| [#133](https://github.com/tomiya7688/city-builder/issues/133) | 税・物流・期間跨ぎの二重処理防止と保存則 | P1 | #48/#86/#91の統合検証 |
| [#134](https://github.com/tomiya7688/city-builder/issues/134) | 要求→設計→Issue→テスト→CIの追跡 | P2 | #67/#76/#109の補完 |
| [#135](https://github.com/tomiya7688/city-builder/issues/135) | EventQueue・Group・履歴の横断メモリ予算 | P2 | #123のキュー診断を拡張 |

## 実装順と依存

1. **破壊的な不整合を防ぐ**: #130（建設と元帳）、#133（期間と在庫）、#128（保存/復元）。各Issueで失敗注入・再送・復元試験を先に作る。
2. **都市シミュレーションの整合を高める**: #129（人口と住戸）、#131（道路変更と影響先）。既存のEvent/Revision/ID契約を使い、画面外でも同じ結果にする。
3. **遊びやすさを保証する**: #132（文字UIと3D UI）。同じコマンドと理由コードを共通化する。
4. **開発の品質と規模を管理する**: #134（仕様トレーサビリティ）、#135（メモリ予算）。計測とCI結果が出るまで「達成済み」と書かない。

## 共通の受入ゲート

- 既存の動作と異なる仕様を導入する場合は、正本の設計文書と関連Issueを更新する。
- 正規WorldStateの変更はProcessのみ。UIプレビュー、文字/3D描画、DataのI/Oでゲームルールを分岐させない。
- EntityIdの同一性、Group共有計算、イベント順序、容量の保存則を維持する。
- 固定seed・同じコマンド列で、倍速/描画ON-OFF/セーブ再開後の結果を照合する。
- 1万/10万/100万IDの負荷は実測し、イベントやIDを間引いて見かけの性能を上げない。
- 改善案のIssue作成は、実装・試験の完了を意味しない。

## 続けて調査する改善候補（未Issue化）

- 道路/地形の曲線・標高・橋・交差の配置操作と誤操作防止。
- 交通の信号・容量・歩行者の競合を統合した負荷試験。
- 3D表示と文字画面の都市情報レイヤーの情報量と操作性。
- 施設の休業/改修中の予約、住民・雇用・学校定員の整合。
- 既存ゲーム比較の追加: Transport Fever 2の旅客/貨物、SimCity 4の地区経済と景観。

## 確認の記録（2027-01-01）

- #128: 期ごとの増設回数を保存に含めた（`CitySessionTest.loadKeepsTheExpansionCountOfThePeriod`）。読込後の続行が保存内容まで一致する（`loadedCityContinuesLikeTheUninterruptedOne`）。乱数・待機購読・網は現在のアプリの都市に無い。
- #130: 建設は完成の予約が通った後に支払う順で、失敗では何も変わらない（`CityCommandsTest.rejectsOverflowingDurationAndResentConstructionWithoutCharging`）。CommandId と費用予約の仕組みは未実装。
- #133: 時刻の進め方を分けても、期の境目で読み込んでも、保存内容が一致する（`periodsAreSettledOnceHoweverTimeIsAdvanced`）。TransactionId/ShipmentId は未実装。
