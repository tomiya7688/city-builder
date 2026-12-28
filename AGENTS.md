# Agent / Contributor Instructions

City Builder にコードや設計文書を追加・編集する際は、このファイルと下記の正本を必ず読む。

- **[正式な詳細設計書（CB-SDD）](docs/design/README.md)** — 実装変更時は対象章のAPI・不変条件・失敗時動作・試験を確認。
- **[一回の作業単位（work-unit）](.claude/skills/work-unit/SKILL.md)** — 「次」の作業の進め方（設計・実装・評価・計測を一回で行い、約5000行を目安にする）。

- [ゲームの完成形・プレイヤー要件](docs/GAME_DESIGN.md)
- [機能とIssueの対応表](docs/DESIGN_TRACEABILITY.md)
- 数値モデル/バランス・実装時: [QUANTITATIVE_MODEL](docs/QUANTITATIVE_MODEL.md)
- State遷移/イベント追加時: [STATE_EVENT_CATALOG](docs/STATE_EVENT_CATALOG.md)
- 対象機能のゲームルール: [地形と建設](docs/WORLD_CONSTRUCTION.md) / [住民と経済](docs/POPULATION_ECONOMY.md) / [交通](docs/TRANSPORT_GAMEPLAY.md) / [公共サービスと環境](docs/CITY_SERVICES_ENVIRONMENT.md)
- UI/コンテンツ/完成判定: [PLAYER_EXPERIENCE](docs/PLAYER_EXPERIENCE.md) / [CONTENT_PROGRESSION](docs/CONTENT_PROGRESSION.md) / [GAME_BALANCE_RELEASE](docs/GAME_BALANCE_RELEASE.md)
- [設計の正本](docs/SIMULATION_DESIGN.md)
- [共通の実装契約](docs/IMPLEMENTATION_SPEC.md)
- ランタイム・イベント/予約・集団の実装時: [ランタイム実行契約](docs/RUNTIME_PROTOCOL.md)
- JVMの型/インターフェース/モジュールの設計時: [技術構成](docs/TECH_STACK.md) / [コンポーネント設計案](docs/JVM_COMPONENT_DESIGN.md)
- 横断歩道・道路・車両/歩行者の実装時: [交通の縦断仕様](docs/TRAFFIC_VERTICAL_SLICE.md)
- 人口・建物・インフラ・経済の実装時: [都市システム統合仕様](docs/DOMAIN_INTEGRATION.md)
- テスト・ベンチマーク時: [検証計画](docs/VALIDATION_PLAN.md)
- [実装順・依存関係](docs/IMPLEMENTATION_ROADMAP.md)
- [機能ごとの実装仕様（Issue #13〜#60）](https://github.com/tomiya7688/city-builder/issues)
- [コーディング規約の正本](docs/CODING_RULES.md)
- [UPD Design の必須境界](https://github.com/tomiya7688/upd-design/blob/main/docs/developers/boundaries.md)
- [tools/blender](tools/blender/README.md) — 建物モデルを Blender（bpy）で作り `.g3dj` に書き出すツール群
- [tools/gui](tools/gui/README.md) — 仮想ディスプレイで画面を撮って検査するツールの一覧
- [windows-uia](windows-uia/README.md) — 窓を Windows UIA に公開するプロバイダと確認用プローブ

## 絶対に守る規約

1. 継承可能な型は **abstract class または interface のみ**。具象クラスの継承禁止。
2. 自作メソッド／関数／コンストラクタの **オーバーロード禁止**。override と混同しない。
3. すべての具象クラスを **final** にする（言語仕様上 final を明示できない型は除く）。
4. **継承より移譲**。1 クラス 1 責務、1 関数 1 処理。
5. **関数内の制御フローネストは 2 段まで**。早期 return、処理の分割を使う。
6. **カプセル化必須**。可変状態を外部へ直接公開しない。
7. **UPD の厳守**。UI は表示、Process は判断と計算、Data は取得・保存。UI と Data の直接通信禁止。イベント・共通部品を使って迂回することも禁止。
8. 画面外の個体を毎フレーム詳細更新しない。**ID を保持しながら共通計算、State 遷移、到達イベントで処理**する。
9. **区間内の移動計算と、境界の進入判定を分離**する。横断前に信号を判定し、通常の横断途中には再判定しない。
10. **遠方の更新は粗くしてよいが、重要なイベントを飛ばさない**。可視範囲の変更で論理結果が変わらないようにする。

## 変更を提案するとき

- 変更先の UPD 層、クラスと関数の責務を説明する。
- 追加した State・イベント・リクエストの発生条件、分割する ID、再開条件を明記する。
- 変更対象Issueにある状態/ID、共有計算、イベント、依存、検証シナリオと**プレイヤーから見える機能の完成仕様**を照合し、共通実装契約と詳細仕様との差異を確認する。
- ID の一意性、集団の分割・統合、通行容量、到達時刻、カメラ切り替えの整合性を確認する。
- 新しいテストを提案・実行し、実行していないテストは実施済みと書かない。
- 不明な技術選定は既成事実にせず、設計上の候補として扱う。

この文書は要約であり、詳細や衝突時の判断は上記の正本を優先する。

- [ハーネス・ループ・グラフ整備](docs/ENGINEERING.md): 検証コマンド・完了条件・依存方向

## サブエージェントの使い方

- サブエージェントは利用可能。モデル配分は、Gemini の場合は **Hydrogen 95% 以上** とする（Claude の場合は haiku 中心）。
- 調査や長い出力の要約は読み取り専用のサブエージェントに分け、結論だけを受け取る。
- 同じファイルを複数のエージェントに同時に編集させない。サブエージェントから別のサブエージェントを起動しない。
- 返ってきた結果は、重要な点だけ主担当が原典で確認する。

