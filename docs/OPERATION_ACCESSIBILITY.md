# 操作・表示・アクセシビリティの設計

## 要約
この文書は、ゲームを操作する三つの経路（CLI、GUI、Windows の UI Automation）と、GPU のない環境での動作、設定の調整を一つにまとめた設計です。都市の操作の正本は `process` にあり、CLI と GUI は同じ操作を呼びます。UIA は Windows 側のプロバイダとして実装し、Wine と .NET のクライアントで検証します。実装は区切りごとに分けて進めます。

## 目的
- 全ての操作（道路、区画、建設、撤去、経済の表示、時刻を進める）を CLI から行えること。
- GUI で都市の盤面を見て、同じ操作を行えること。
- Windows の UI Automation（UIA）から、画面の文字・操作の対象を読めること。
- GPU がない環境でも、CLI と文字の画面で全部の操作ができること。
- 画面の負荷と処理の細かさを、設定ファイルで調整できること。

## 全体の構造
| 層 | 役割 | 置き場 |
| --- | --- | --- |
| 操作の正本 | 都市の状態を変える操作と、表示用の読み取り | `process`（CityCommands、WorldStepRunner、EconomyPulse） |
| 操作の文法 | 文字の一行を操作へ直す（CLI と GUI の入力で共有） | `ui`（新設の `OperationParser`） |
| CLI | 標準入出力で一行ずつ操作する | `ui`（TextFrontEnd） |
| GUI | libGDX で盤面と情報を描き、同じ操作を呼ぶ | `ui`（CityBuilderApp） |
| UIA | 画面の要素を Windows に公開する | `windows-uia`（新設の .NET モジュール、Windows 専用） |

`process` は `ui` を参照しません。UIA のモジュールは、ゲームの状態を読むだけで、状態を変えません。

## CLI の操作
- 一行に一操作。全角と半角の空白を区切りにする。
- 操作の一覧（初版）:
  - `道路 <x1> <y1> <x2> <y2>`: 道路を引く（`CityCommands.placeRoad`）
  - `区画 <id> <x1> <y1> <x2> <y2>`: 区画を置く（`placePlot`）
  - `用途 <区画> <住宅|商業|工業>`: 区画の用途を決める（`zonePlot`）
  - `建設 <建物番号> <区画> <用途> <期間ms> <容量>`: 建設を始める（`startBuilding`）
  - `撤去 <建物番号>`: 撤去する（`demolishBuilding`、既に実装）
  - `経済`: 商品ごとの在庫・不足・輸送中を表示する
  - `時刻 <ミリ秒>`: 論理時刻を指定の時刻まで進める（`WorldStepRunner.advanceTo`）
  - `状態`: 時刻、建物の数、住民の数を表示する
  - `ヘルプ`: 操作の書き方を表示する
- 失敗は理由つきで表示する（`CommandResult` の理由をそのまま出す）。
- 不明な操作、引数の誤りは、入力を変えずに一行で案内する。

## GUI の都市描画
- 盤面は、セルの格子で描く。道路、区画（用途の色）、建物を層で重ねる。
- 描く順番: 地面、敷地（用途の色。未定は灰色）、建物（状態の色。敷地の中を少し縮めて描く）、道路。
- 配置: 上端の文字の帯（高さ 160 ピクセル）の下に、盤面を整数倍のセルで中央に収める（`BoardFit`）。文字の帯は半透明の黒で覆い、盤面の上でも読めるようにする。
- 盤面の中身は `CityBoard.snapshot` の写し（読み取り専用の値）から描く。描画は都市の状態を変えない。
- 情報の表示は、CLI の `状態` と `経済` と同じ文言を使う。
- 操作は、入力欄（CLI と同じ操作の文法）と、マウス（区画の範囲の指定）の二つで行う。マウスの操作は、同じ `OperationParser` の結果に変換してから `process` を呼ぶ。
- GPU がない時は、CLI の経路で全部の操作ができる（GUI は使えなくても、操作の欠けがない）。

## UIA（Windows の UI Automation）
- 公開する要素: ウィンドウ、時刻の表示、入力欄、結果の表示、盤面の要約（建物の数と区画の数）。盤面の個々のセルは公開しない（量が多いため）。
- 実装: .NET の `System.Windows.Automation.Provider`（または UIA の COM インターフェース）で、`IRawElementProviderSimple` を実装する。Windows 専用のモジュール `windows-uia` に置き、Java 側とは、テキストで書く状態のファイルかローカルのソケットで受け渡す。
- 状態の受け渡し: ゲームは、画面の文字の行と操作の結果を、ローカルの状態ファイル（JSON）へ書く。`windows-uia` は、そのファイルを読んで要素を公開する。
- 状態ファイルの場所: 環境変数 `CITY_BUILDER_UIA_STATE` で指定した時だけ書く（指定が無ければ書かない）。
- 状態ファイルの中身（JSON、キーの順番は固定）: `clock`（時刻）、`guide`（操作の案内）、`input`（入力中の一行）、`result`（直前の結果）、`roads`・`plots`・`buildings`（盤面の数）。
- 書き方: 内容が変わった時だけ書き、一時ファイルを経由して置き換える（読み手が途中の内容を読まないように）。書けない時は一度だけ標準エラーに出し、ゲームは続ける。
- 実装状況: 状態ファイルの書き出しは実装済み（`UiaState` と `UiaStateFile`）。
- `windows-uia/Provider`: ウィンドウの要素を公開する最小のプロバイダです。名前に時刻、ヘルプに操作の案内、種類はウィンドウを返します。状態ファイルは要素を求められるたびに読みます。`net8.0-windows` でビルドでき、`win-x64` で単体の実行形式に発行できることを、Linux 上の .NET SDK 8.0.410 で確かめています。
- `windows-uia/Probe`: 確認用の UIA クライアントです。プロセス番号の窓を探し、名前と案内と種類を表示します。
- 未確認: Wine での実行。この環境の Wine は、`cmd /c echo` でも `free(): invalid pointer` で異常終了するため、プロバイダの実行時の動作（UIA の要素が実際に見えるか）は確かめていません。Windows 実機での確認が必要です。
- 未実装: 入力欄や結果の要素（子要素）、入力欄への文字の送信、パターン（値の読み書き）。
- ゲームの操作を UIA から行うのは、初版では入力欄への文字の送信に限る。

## エミュレータと検証（Windows の実機がない環境）
- Linux で、Wine（Windows の互換層）を使う。Wine に .NET 実行環境（wine-mono か .NET Framework）を入れ、UIA のクライアント（UIAutomationClient）でゲームのウィンドウと要素を読めるかを確かめる。
- 検証の手順:
  1. Wine で `windows-uia` を起動し、状態ファイルの要素が UIA のツリーに現れることを確かめる。
  2. UIA クライアントで要素の名前と値を読み、CLI の出力と一致するかを確かめる。
  3. 入力欄に文字を送り、結果が状態ファイルに反映されるかを確かめる。
- Wine の UIA の対応は部分的なため、確かめられない要素が出た場合は、設計に未対応として明記する。

## GPU のない環境
- デスクトップ版は、OpenGL の画面を作れない時、CLI の文字の画面へ切り替える（ADR-038）。
- ソフトウェア描画（Mesa の llvmpipe）でも GL の画面は動くことを確かめている。
- GPU の負荷は、`graphics.fps` と `graphics.vsync` で抑えられる（ADR-039）。

## 設定
- `city-builder.settings`（環境変数 `CITY_BUILDER_SETTINGS` で指定）の key=value（ADR-039）。
- 画面: `graphics.width`、`graphics.height`、`graphics.fps`、`graphics.vsync`、`graphics.font_size`。
- 処理の細かさ: `simulation.step_ms`（論理の一歩の長さ、既定 1000 ミリ秒）。時刻の操作 `時刻 <歩数>歩` が、この長さ（ミリ秒）で時刻を進める（実装済み）。
- 自動の時刻の進み: `simulation.realtime`（既定 `true`）。普通に遊ぶと時刻は自然に進み、`false` にした時だけ止まる。進みは、描画のフレームごとの経過時間を `RealtimeStepper` で一歩の整数倍の歩数に変えて進める（実装済み）。一フレームの歩数には上限（既定 100 歩）があり、固まった後の一気の進みを防ぐため、上限を超えた分は捨てる。文字だけの画面は操作を待つ仕組みのため、自動の進みは GPU の画面でだけ働く。設定の検証は起動時に行う。

## 区切り（実装の順番）
1. `OperationParser` と CLI の操作（道路、区画、用途、建設、経済、時刻、状態、ヘルプ）。`process` の既存の操作につなぐ。
2. 論理時刻の刻みに `simulation.step_ms` を使う（`時刻 <歩数>歩` と、`simulation.realtime` の既定有効な自動の進みで実装済み）。
3. GUI の盤面の描画（層、用途の色、建物）と、マウスの範囲指定。
4. `windows-uia` の状態ファイルの書き出しと、UIA の要素の公開。
5. Wine による UIA の検証（クライアントで要素と値を読む）。

## 未確定事項
- UIA の要素の名前の付け方（日本語の名前を、どこまで読み上げ用に分けるか）。
- マウスの範囲指定の操作（ドラッグの開始と終了の扱い）。
- Wine の UIA 対応の範囲。確かめた結果で、設計を変える可能性がある。

## バランスの設定

- 都市は `city-builder.balance`（環境変数 `CITY_BUILDER_BALANCE` で指定）から組み立てる。ファイルが無い時は、都市は未接続のまま起動し、操作には「都市は未接続です」と返す（ADR-040）。
- 都市の値（`city.*`）: `city.terrain.width` / `city.terrain.height`（8〜512）、`city.fiscal.periodMs`（1 以上）、`city.tax.perResident`、`city.tax.businessPerBuilding`、`city.build.cost`（0 以上）、`city.notification.capacity`（1〜100000）。すべて必須で、未知の `city.` のキーは拒否する。
- 経済の値（`economy.periodMs`、`store.slotUnits`、`production.slotUnits`、`purchase.<商品>`、`recipe.<原料>.<製品>`）は ADR-035 の読み込みに従う。
- 例は `config/city-builder.balance.example`。値は検証前の仮の値で、実際の値は検証のあとに決める。

## 実装の状況

- 完了: 文法の解析（`OperationParser`、全角と半角の空白に対応）、操作の型（`Operation` と各操作）、操作の実行（`OperationRunner`、道路・区画・用途・建設・撤去・時刻・経済・状態・ヘルプ）、一行の入り口（`CityCommandText`）。テストは ui の `OperationParserTest`、`OperationRunnerTest`、`CityCommandTextTest`。
- 完了（起動の接続）: `city-builder.balance` の読み込み（`CityBalanceReader`、`CityBalance`）と、起動時の都市の組み立て。CLI と画面は同じ都市と時計を使う。文字の画面で、道路・区画・用途・状態・時刻を動かして確かめた。
- 完了（盤面の描画）: `CityBoard`（写しの作成）、`BoardFit`（配置）、`CityBoardRenderer`（層の描画）、`CityBuilderApp` への組み込み。テストは `CityBoardTest` と `BoardGeometryTest`。
- 完了（マウスの範囲指定）: 盤面の上で押して動かして離すと、区画の操作（`区画 <番号> x1 y1 x2 y2`）を、Enter なしで確定する（`BoardPointer`、`PlotDrag`）。CLI と同じ解析を通る。入力欄に打ちかけている時は何もしない。
- 完了（道路のマウス操作）: Tab で道路モードに切り替え、盤面の上で始点から終点へドラッグすると、`道路 x1 y1 x2 y2` を確定する。もう一度 Tab で区画モードに戻る。
- 未完了: UIA の状態ファイルと要素。Wine での UIA の検証。
- 時刻の単位は、`WorldStepRunner.advanceTo` と `SimulationClock.tick` の値（ミリ秒として表示）に合わせている。単位の確認は、接続の区切りで行う。

## 決めたこと（GUI の見た目と表示）

- 見た目は 2.5D（等角投影）にする。盤面の格子は既存のセル座標をそのまま使い、建物は高さのある直方体として描く。高さは用途と状態で変える。描画は ShapeRenderer で行い、文字の画面と座標を共有する。
- 雇用は、住宅以外の建物一棟あたり 10 人（仮の値）とし、バランスの設定に書く。統計の表示（CityStatisticsView）は、右側の欄に接続する。
- 外部の GUI スキルは、libGDX 向けのものが見つからなかったため入れない。既存の設計書と規約に従う。
- CI で AI が GUI を評価する仕組みは作らない。

## GUI の自動検査（AI を使わない分）

- 画面の差分: CI で撮った盤面の範囲を、基準の画像と画素で比べる（ずれ 1% で失敗、`tools/gui/pixel_diff.py`）。
- コントラスト: 文字（白）と、帯を重ねた背景の比を WCAG の定義で計算し、4.5:1 未満で失敗する（`GuiLayoutCheckTest`）。
- 文字の幅: 列数の上限いっぱいの文字が、既定の窓の幅に収まるかを計算で確かめる（`GuiLayoutCheckTest`）。
- 文字の重なり: 文字の帯の高さと、行ごとの基準線と下端のはみ出しを座標で比べる（`TextOverlapCheckTest`）。下端のはみ出し量 8px は仮の値で、フォントの計測で確かめ直す。帯は窓の高さの半分までに収めるため、文字の行の上限を 8 行（`ScreenTextFrame.MAX_LINES`）にする。入力行は上限を超えても残す（先に絞ると入力行が消えるため、絞りは組み立ての段階で行う）。
- 遊びの設計: 標準の開始手順（道路・区画・住宅）で、最初の住宅が 10 秒以内に操業し、残高が負にならないことを確かめる（`DesignPlaythroughTest`）。開始資金 `city.treasury.start`（仮の値 1000、省略時も 1000）を入れたことで、開始時に一棟も建てられない状態を直した。省略できるため、既存の設定ファイルも起動できる。
- 遊びの設計（未実装・検査の穴）: 住宅が操業しても住民が自動で入居しないため、税収が一度も増えない。住民の入居（需要と雇用に応じた入居）を決めて実装し、税収が増えることを検査に加える。
- 上部バー（実装済み）: 画面の上端に、時刻・残高・操作モードを一行で出す（`HudText` と `CityBuilderApp.drawHud`）。文字の行の時刻は上部バーに移し、重複を消した。盤面は上部バーの下の領域に描く。基準の画像は、この画面で撮り直した。
- 右側の統計パネル（実装済み）: `CityStatisticsView` の内容を、盤面の右側に出す（幅 440px）。用途ごとに「稼働・建設・撤去・空室・放棄」を一行で出し、住民・世帯・住宅の空き・雇用・資金を続ける。雇用の値は `city.jobs.perBuilding`（仮の値 10、省略可）。行が下端に入らない時は、それ以上の行を描かない。文字列の形式は `CityStatisticsViewTest` で固定している。
- GUI の評価: 画面は作り直しが必要（上部バー、右側の統計、盤面の広さ、2.5D の建物）。作り直すまで、GUI の評価は 0 点とみなす。
- 未実装: UI Automation の木構造（Windows の CI で確かめる）、描画の時間、AI による判定。

