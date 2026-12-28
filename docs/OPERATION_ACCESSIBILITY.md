# 操作・表示・アクセシビリティの設計

> 最終確認日: 2026-12-20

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
  - `建設 <建物番号> <区画> <用途> <期間ms> <容量>`: 建設を始める（`startBuilding`）。用途が住宅のときは `<容量>` を省略でき、省略時は設定値 `city.housing.capacity`（既定 4）を使います。住宅以外は容量の省略を拒否します。
  - `撤去 <建物番号>`: 撤去する（`demolishBuilding`、既に実装）
  - `経済`: 商品ごとの在庫・不足・輸送中を表示する
  - `時刻 <ミリ秒>`: 論理時刻を指定の時刻まで進める（`WorldStepRunner.advanceTo`）
  - `状態`: 時刻、建物の数、住民の数を表示する
  - `ヘルプ`: 操作の書き方を表示する
  - `設定`: 画面（ウィンドウの幅・高さ、フレームの上限、垂直同期）と処理（一歩の長さ、自動の進み）の現在の値を表示する。変更は次の起動から設定ファイルで行い、引数付きの `設定` は拒否して案内する（`SettingsOperation`）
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
- Windows の CI（`.github/workflows/uia-windows.yml`）: プロバイダを起動し、確認用クライアントで窓の子要素（名前・種類・矩形）を読み、期待する名前が出るかを確かめます。
  この確認は、Windows の実行環境でだけ行えます。ローカルの Linux（Wine）では、プロバイダが起動できないため確かめられません。
- Windows での木の読み取り: CI（`uia-windows`、`84b141b`）の実行結果は未確認です。窓の子要素「HUDの行」と「入力欄」が読めるかは、親が CI の結果を確かめるまで確認済みとしません。
- 未確認: Wine での実行。この環境の Wine は、`cmd /c echo` でも `free(): invalid pointer` で異常終了するため、プロバイダの実行時の動作（UIA の要素が実際に見えるか）は確かめていません。Windows 実機での確認が必要です。
- 入力欄は、入力が空でも edit の要素として常に出す。結果は帯の行で出し、同じ文を別の要素にはしない（読み上げで二回読まれるため）。
- 未実装: 入力欄への文字の送信、パターン（値の読み書き）。
- 画面の要素（上部バー・統計パネル・文字の帯・入力欄）は、状態ファイルの `elements`（役割と名前）として出力します。
  役割は `text` と `edit` の二種類です。C# 側では `RoleMap` と `ElementProvider` が、この役割を UIA の型へ対応づけます。
  `RootProvider` は `IRawElementProviderFragmentRoot` を実装し、要素を窓の子として並べます（`ElementProvider` は `IRawElementProviderFragment`）。
  ビルドは通りますが、Windows の UIA での木の動作は未確認です。Wine では確かめられないため、Windows の環境で確かめます。
  要素の矩形は、x・y を描画の文字の位置から作ります（y は画面の上を原点にした基線の位置）。
  幅と高さは、描画と同じフォントで文字を測って入れます（フォントが無い時は 0）。
  状態ファイルの x・y は窓の中の座標です。UIA に返すときは、窓の画面上の原点を足して画面の座標にします。
  文字の矩形の上端は、描画の文字の上端と同じ位置です（`TextPlacements.screenTop`）。描画の y は文字の上端として扱うため、文字の高さは引きません。
  状態ファイル（`CITY_BUILDER_UIA_STATE`）を使う時は、窓を画面の左上（0,0）に置きます。撮った画面の座標と UIA の窓の座標を一致させ、文字の矩形の確認を正しく行うためです。中央に置くと、矩形が約 40px ずれて文字の要素が失敗します。 基準の画面（`tools/gui/baseline/screen.png`）も、窓を左上に置いて撮ったものに更新しました。窓の位置だけを揃えると、旧い基準との差は 0.03% で、閾値 1% の内側です。
  CI（`uia-windows`）は、HUD の行の矩形が窓の矩形の中に入ることを確かめます。
  未完了: 入力欄の矩形（文字の位置を持たないため 0 のまま）。文字の矩形が描画の文字と合うかは、まだ確かめていません。
- ゲームの操作を UIA から行うのは、入力欄への文字の送信に限る。
- 要素のキーボードでのフォーカス: 要素は `IsKeyboardFocusable` を真にし、`SetFocus` でフォーカスを受ける。窓は、フォーカスのある子要素を `GetFocus` で返す。フォーカスは読み上げのためのもので、要素を押す操作は含まない。
  Windows の CI（`uia-windows`）は、入力欄に `SetFocus` を呼び、`HasKeyboardFocus` が真になることを確かめます。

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
- 維持費と初期値の根拠: `city.upkeep.perBuilding`（稼働中の建物一棟あたり、期間ごと、既定 5）を足し、税を下げた（住民 25、事業所 20）。建設費 500 は、住民が満員の住宅（4 人）で約 5 周期で取り戻せる（100 − 5 の差し引き）。初期資金は 1500 にし、標準の開始で 3 棟まで建てられるようにした。根拠は、Cities: Skylines II の維持費（市域の拡大で増え、収入と釣り合う）と、SimCity（2013）の税（高いと住民が入らない）。数値は仮で、遊びの確認（人が動かして待ち時間を見る）で決め直す。
- 経済の値（`economy.periodMs`、`store.slotUnits`、`production.slotUnits`、`purchase.<商品>`、`recipe.<原料>.<製品>`）は ADR-035 の読み込みに従う。
- 例は `config/city-builder.balance.example`。値は検証前の仮の値で、実際の値は検証のあとに決める。
- 住宅と商業を二棟目まで増やした検査（`SecondHouseExpansionTest`、到着 2 人／期間）では、期間 10 の終わりに住民は 8 人（単独の住宅の上限 4 を超える）、残高は 1125 になった。残高は期間 1 から 10 まで負にならず、二棟目の商業は残高が建設費 500 以上になった期間 5 に建てた。
- 以上の数値は、住宅が二棟（計 8 人）で頭打ちになることを示す。住宅をさらに増やす場合は、同じ検査で住民と残高を測り直す。

## 実装の状況

> 確認日: 2026-12-20。コードを読んで確かめた結果です。試験の実行と、画面の目視の確認は、この確認では行っていません。

### テキストの操作（CLI と画面の入力欄）

解析は `OperationParser`（先頭の語で操作を決め、全角と半角の空白で区切る）、操作の型は `Operation`、実行は `OperationRunner`、一行の入り口は `CityCommandText` が受け持ちます。

| 操作 | 状態 | 根拠（ファイル名） |
| --- | --- | --- |
| 道路 | 実装済み | `OperationParser.kt`、`OperationRunner.kt`（`placeRoad`）。画面では Tab の道路モードで、ドラッグして引けます（`CityBuilderApp.kt`） |
| 区画 | 実装済み | `OperationParser.kt`（`placePlot`）。画面のマウスの範囲指定は `PlotDrag.kt`、`BoardPointer.kt` |
| 用途 | 実装済み | `OperationParser.kt`（語は 住宅・商業・工業・オフィス・学校）、`OperationRunner.kt`（`zonePlot`） |
| 建設 | 実装済み | `OperationParser.kt`（`startBuilding`）、`OperationRunner.kt` |
| 撤去 | 実装済み | `OperationParser.kt`、`DemolitionCommandText.kt`、`OperationRunner.kt`（`demolishBuilding`） |
| 経済 | 実装済み | `Operation.kt`（`EconomyOperation`）、`OperationRunner.kt`（`economy`） |
| 時刻 | 実装済み | `時刻 <ミリ秒>` と `時刻 <歩数>歩`（`AdvanceOperation`、`AdvanceStepsOperation`、`OperationRunner.kt`） |
| 状態 | 実装済み | `Operation.kt`（`StatusOperation`）、`OperationRunner.kt`（`status`） |
| ヘルプ | 実装済み | `Operation.kt`（`HelpOperation`）、`OperationRunner.kt`（`HELP`） |
| 設定 | 実装済み（表示のみ） | `SettingsOperation.kt`、`OperationParser.kt`。引数付きの `設定` は拒否し、設定ファイルで変えるよう案内します |
| 視点 | 一部（解析と命令の受け口まで） | `ViewCommandParser.kt`、`ViewCommandQueue.kt`、`OperationRunner.kt`。回転・傾き・ズーム・戻すを解析し、命令を溜めます。反映するのは 3D のカメラだけ（`CityBuilderApp.kt` の `applyViewCommands`）です。2D と CLI では命令を取り出さないため、効果はありません。応答は「命令を出しました」と返します |

確認した操作は 12 項目です（視点を含む 11 操作と、時刻の歩数）。

### UIA の要素（ui 側の状態ファイルと windows-uia）

| 項目 | 状態 | 根拠（ファイル名） |
| --- | --- | --- |
| 状態ファイルの書き出し（`CITY_BUILDER_UIA_STATE`） | 実装済み | `UiaState.kt`（`UiaStateFile`）、`desktop/.../Main.kt` |
| 要素の一覧（`UiaElementCatalog.elements`） | 実装済み | `UiaElementCatalog.kt`、`CityBuilderApp.kt`（`publishUiaState` で渡す） |
| 要素: 上部バー・統計パネル・文字の帯（役割 `text`） | 実装済み | `UiaElementCatalog.kt`、`UiaState.kt` の `elements` |
| 要素: 入力欄（役割 `edit`、名前は固定） | 実装済み | `UiaElementCatalog.kt`（`INPUT_NAME`） |
| 入力欄の矩形 | 未実装（0 のまま） | `CityBuilderApp.kt`（入力欄は位置を持たないため 0 を入れる） |
| 3D の視点の状態の要素（`cameraStateElement`） | 関数のみ実装（画面から未接続） | `UiaElementCatalog.kt`。呼び出しは試験 `UiaElementCatalogTest.kt` だけです |
| windows-uia の窓と要素（`IRawElementProviderFragmentRoot` と `IRawElementProviderFragment`） | 実装済み（Windows での動作は未確認） | `windows-uia/Provider/RootProvider.cs`、`ElementProvider.cs`、`RoleMap.cs`、`StateFile.cs`、`Program.cs` |
| キーボードのフォーカス（`IsKeyboardFocusable`、`SetFocus`、`GetFocus`） | 実装済み | `windows-uia/Provider/ElementProvider.cs`、`RootProvider.cs` |
| 確認用の UIA クライアント | 実装済み | `windows-uia/Probe/Program.cs` |
| 入力欄への文字の送信、値の読み書き（ValuePattern） | 未実装 | `windows-uia/Provider` に該当する実装がありません |

確認した項目は 10 項目です。Wine での動作と、Windows の実機での木の読み取りは、この確認では行っていません。

### 3D（既定は 2D）

| 項目 | 状態 | 根拠（ファイル名） |
| --- | --- | --- |
| 2D の盤面（既定） | 実装済み | `CityBoardRenderer.kt`。`CityBuilderApp` の `threeD` の既定は `false` です |
| 3D への切り替え | 実装済み | `desktop/.../Main.kt`（環境変数 `CITY_BUILDER_THREE_D=1` で有効） |
| 3D の盤面（地面・道路・敷地の板・建物の箱） | 実装済み（画面での確認は未実施） | `Board3DRenderer.kt`、`BoardMeshData.kt` |
| 3D の建物の陰影 | 実装済み | `BoardMeshData.kt`（`BoardShading.shade`）。2D の建物は `BuildingFaces.shade` のままです |
| 拡大縮小 | 実装済み | `CityCamera.kt`（`zoom`）、`CameraInputController.kt`（ホイール、`onScroll`） |
| 回転（水平） | 実装済み | `CityCamera.kt`（`rotate`）、`CameraInputController.kt`（右ドラッグ、矢印キー） |
| 傾き（見下ろす角） | 実装済み | `CityCamera.kt`（`rotate` の pitch）、`CameraInputController.kt` |
| 注視点の枠合わせ | 実装済み | `CityCamera.kt`（`focusBoard`、`focusArea`）、`CityBuilderApp.kt` |
| 3D の盤面の選択（セルの判定） | 実装済み | `BoardPicking.kt`、`CityBuilderApp.kt`（`cellAt3D`） |
| 視点の文字の命令（`視点 回転・傾き・ズーム・戻す`） | 実装済み（3D のときだけ反映） | `CityBuilderApp.kt`（`applyViewCommands`） |
| 3D の既定化 | 未実施 | `CityBuilderApp.kt` の `threeD` の既定は `false` のままです |

確認した項目は 11 項目です。

### 合計と残りの作業

- 確認した項目: 操作 12、UIA 10、3D 11 の計 33 項目です。
- 未実装: 入力欄の矩形、入力欄への文字の送信、値の読み書き、3D の既定化です。
- 未接続: 3D の視点の状態の要素（関数はあるが画面から呼ばれていない）、2D と CLI での視点の命令（取り出されず効果がない）です。
- 未確認: Wine と Windows での UIA の木、3D の画面の目視です。


### 建物の模型と街路樹（tools/blender）

| 項目 | 状態 | 根拠（ファイル名・関数名） |
| --- | --- | --- |
| 住宅のベランダの手すり | 実装済み | `tools/blender/build_buildings.py` の `_build_residential`。階ごとに薄い箱の手すり 1 個（`res_balcony_<階>`、幅 2.4 m・高さ 0.9 m）を、前面の中央の窓の列の下に置きます。床の板（`res_balcony`）は別に 1 個です。住宅は 88 個（利用者の計数。この確認では再計測していません） |
| 切妻の屋根の縁 | 実装済み | `tools/blender/build_buildings.py` の `_build_residential`。屋根の下端の外形に沿って、`res_roof_edge_front`・`_back`・`_left`・`_right` の 4 個を載せます |
| 街路樹 | 実装済み（`BUILDINGS_TREES=1` の時だけ） | `tools/blender/build_trees.py`（`place_street_trees`）、`render_buildings_preview.py`（範囲は `_building_x_range` で求める。求める前に `bpy.context.view_layer.update()` で行列を更新）、`measure_trees.py`。本数は修正後 40 本（利用者の計測の結果。この確認では再計測していません） |

## 決めたこと（GUI の見た目と表示）

- 見た目は 2.5D（等角投影）にする。盤面の格子は既存のセル座標をそのまま使い、建物は高さのある直方体として描く。高さは用途と状態で変える。描画は ShapeRenderer で行い、文字の画面と座標を共有する。
- 雇用は、住宅以外の建物一棟あたり 10 人（仮の値）とし、バランスの設定に書く。統計の表示（CityStatisticsView）は、右側の欄に接続する。
- 外部の GUI スキルは、libGDX 向けのものが見つからなかったため入れない。既存の設計書と規約に従う。
- CI で AI が GUI を評価する仕組みは作らない。

## 文字の矩形の確認方法（決定）

- 目的: UIA に返す文字の矩形（x・y・幅・高さ）が、画面に実際に描かれた文字の範囲と合うことを確かめる。
- 決定: 矩形の値は、描画と同じフォントで `GlyphLayout` が測った値を使う（`CityBuilderApp.publishUiaState`）。この値を、描画の文字の範囲の正として扱う。
- 理由: 描画の画素から文字の範囲を逆算するのは、フォントの余白や影に左右され、判定が不安定になる。同じフォントの測定値は、描画と同じ計算に基づく。
- 確かめる手段（次に実装する）:
  1. ヘッドレスの試験では、フォントを読めないため、矩形の値を直接比べない。
  2. GUI の画面キャプチャ（`tools/gui/capture_gui.sh`）で得た画像の、矩形の範囲に文字の画素があることを確かめる。判定は、既存の画素の検査と同じ閾値の考え方に従う。
- 実装: `tools/gui/rect_text_check.py` が、矩形の中の明るい画素の割合を求め、既定の 2% 以上なら文字ありとします（試験は `tools/gui/test_rect_text_check.py`）。CI（`gui-checks.yml`）は、`tools/gui/check_uia_text.py` で、状態ファイルの文字の要素ごとに判定します。この接続は、CI の結果が出るまで未確認です。
- 範囲外: 文字の矩形と描画の文字が一致する厳密な画素の比較は行わない。窓の見た目の変化は、既存の画素の差分検査（`tools/gui/pixel_diff.py`）で別に確かめる。

## GUI の自動検査（AI を使わない分）

- 画面の差分: CI で撮った盤面の範囲を、基準の画像と画素で比べる（ずれ 1% で失敗、`tools/gui/pixel_diff.py`）。
- コントラスト: 文字（白）と、帯を重ねた背景の比を WCAG の定義で計算し、4.5:1 未満で失敗する（`GuiLayoutCheckTest`）。
- 文字の幅: 列数の上限いっぱいの文字が、既定の窓の幅に収まるかを計算で確かめる（`GuiLayoutCheckTest`）。
- 文字の重なり: 文字の帯の高さと、行ごとの基準線と下端のはみ出しを座標で比べる（`TextOverlapCheckTest`）。下端のはみ出し量 8px は仮の値で、フォントの計測で確かめ直す。帯は窓の高さの半分までに収めるため、文字の行の上限を 8 行（`ScreenTextFrame.MAX_LINES`）にする。入力行は上限を超えても残す（先に絞ると入力行が消えるため、絞りは組み立ての段階で行う）。
- 遊びの設計: 標準の開始手順（道路・区画・住宅）で、最初の住宅が 10 秒以内に操業し、残高が負にならないことを確かめる（`DesignPlaythroughTest`）。開始資金 `city.treasury.start`（仮の値 1500、省略時も 1500）を入れたことで、開始時に一棟も建てられない状態を直した。省略できるため、既存の設定ファイルも起動できる。
- 住民の入居（実装済み）: 住宅が操業すると、需要と雇用に応じて住民が入居する。1 つの財政周期ごとに `city.population.arrivalsPerPeriod` 人（既定 2）が来て、空室と雇用の範囲で入る（`PopulationRules`・`ResidentArrivals`・`WorldStepRunner`）。住民の ID は周期から決まるため、保存しなくても同じ結果になる。保存（スナップショット）への配線は未実装。
- 上部バー（実装済み）: 画面の上端に、時刻・残高・操作モードを一行で出す（`HudText` と `CityBuilderApp.drawHud`）。文字の行の時刻は上部バーに移し、重複を消した。盤面は上部バーの下の領域に描く。基準の画像は、この画面で撮り直した。
- 右側の統計パネル（実装済み）: `CityStatisticsView` の内容を、盤面の右側に出す（幅 440px）。用途ごとに「稼働・建設・撤去・空室・放棄」を一行で出し、住民・世帯・住宅の空き・雇用・資金を続ける。雇用の値は `city.jobs.perBuilding`（仮の値 10、省略可）。行が下端に入らない時は、それ以上の行を描かない。文字列の形式は `CityStatisticsViewTest` で固定している。
- 統計パネルの行数は上限 20 行（定数 `MAX_LINES`、需要込みの全行数に合わせた値）。上限を超えた時は先頭 19 行を表示し、最後の行を「…ほか N 行」（N は省いた行数）にする。省略の行も上限の一行に数える。上限を 20 行にしたのは全行数が 20 行のためで、省略の分岐は今は通らない。
- 画面の配置と 2.5D（実装済み）: 既定の窓は 1280×720。上端に上部バー、下端に入力欄（操作の案内・入力中の行・直前の結果）、その間に盤面（左）と統計パネル（右、幅 440px）を置く。盤面は残りの領域いっぱいに、マスの大きさを整数で合わせる（既定の 64×48 では一マス 11px）。建物は 2.5D の箱として描く（側面は上面より暗い色、高さはマスの 1.2 倍。0.45 倍では平面に見えたため上げた）。奥の建物から手前へ描く（`BuildingFaces`）。入力欄の下端の余白は、文字の下にはみ出さない量（仮の値 24px。フォントの計測で確かめ直す）。
- GUI の評価: 画面は作り直しが必要（上部バー、右側の統計、盤面の広さ、2.5D の建物）。作り直すまで、GUI の評価は 0 点とみなす。
- AI による画面の採点（実装済み・実機の既定モデルでは判定不能）: `tools/gui/vlm_judge.py` が、オープンな視覚言語モデル（既定 HuggingFaceTB/SmolVLM-256M-Instruct、APIキー不要、CPU）で4 観点（見やすさ・文字・建物・情報）を採点する。各観点は「はい／いいえ」で答える問いを 2 つずつ尋ね、回答の先頭が「はい」か「いいえ」のものだけを判定とし、それ以外は判定不能とする。「いいえ」が良い答えの問い（例: 文字が欠けていませんか）は反転して数え、点数は 10 × 良い答えの数 ÷ 問いの数を四捨五入して決める。平均が 6 未満、または判定不能の観点があれば CI を失敗にし、採点の配線は `tools/gui/test_vlm_judge.py` で確かめる（モデルは使わない）。実機の既定モデルは、すべての問いに「150」と答えたため 4 観点とも判定不能になった。閾値 6 は仮の値。
  - 段階的な採点: CI は軽いモデル（256M）で毎回採点する。軽いモデルが判定不能、または不合格の時だけ、重いモデル（既定 HuggingFaceTB/SmolVLM-Instruct、2.2B）で採点し直し、その結果を合否にする。重いモデルは、通常の push では呼ばない。2.2B は、この画面で建物の観点だけ答えたため、まだ合格の根拠にはならない。
  - 判定の入力: 撮影の画面を横 640px に縮めて渡します（CPU で採点の時間を抑えるため）。重いモデルの段には 20 分の制限時間があり、超えたら、その段だけが失敗します。
- 配置の計算検査（実装済み・画面とは未接続）: `LayoutChecker` が、要素の座標・色・大きさから、文字と背景の WCAG コントラスト比（4.5 未満は落とす）、同じ行の上端のずれ（2px を超えたら落とす）、余白（12px 未満は落とす）、同じ種類の文字の大きさの不揃いを計算で見つける。テストは `LayoutCheckerTest` の 6 件。`ScreenLayoutAudit` が、描画で使う定数（上部バーの色と余白、統計パネルの色と余白、文字の大きさ）から、上部バーの一行、統計パネルの先頭三行、文字の帯の先頭三行を検査の入力にする。テストは `ScreenLayoutAuditTest` の 2 件で、今の画面には欠点が無いことを確かめる。統計パネルの余白は下限（12px）ちょうどで、下限を下げると検査が落ちる。下端の文字の帯の先頭三行も入力に加えた（背景は半透明の黒を重ねた黒として扱う）。描画と検査は `TextPlacements` の同じ式で文字の位置を作るため、接続済み。配置検査は、`build.yml` の `./gradlew check`（Ubuntu・macOS・Windows）の中の試験として、CI の合否に入っている（`ScreenLayoutAuditTest` と `LayoutCheckerTest`）。描画は、ここで作った位置にそのまま文字を描く（位置の式は変えていない）。検査は、既定の窓（1280×720）と、800×600・1920×1080 の位置を使い、どの大きさでも欠点が無いことを `ScreenLayoutAuditTest` で確かめる。
- 描画の時間（実装済み）: 1 フレームの CPU 仕事（GPU を除く）が 60 fps の予算 16 ms 未満かを確かめる（`FrameBudgetTest`）。満員に近い盤面（64×48、建物 200 棟）で、盤面の写し（`CityBoard.snapshot`）、窓への収まり（`BoardFit.fit`）、建物の並べ替えと面の矩形（`BuildingFaces`）、敷地と道路のセルの矩形を、描画と同じ順に 60 回行い、最初の 10 回を捨てた中央値が 16 ms 未満であることを検査する。GL の描画時間は含まない。計測の例（この作業環境、3 回の実行）: 中央値 0.6〜1.3 ms、最大 1.9〜4.9 ms。予算を緩めて通すことはしない。
- 学習済みの見た目の指標（検討・不採用）: pyiqa の MUSIQ と MANIQA を、良い画面 3 枚と、劣化させた悪い画面 5 枚（ぼかし・パネルのずれ・コントラスト低下・文字の重なり）で採点した。ぼかしには反応したが、文字の重なり（MUSIQ 65.40、MANIQA 0.516）とコントラスト低下は良い画面より高く出た。これらは画像の画質（鮮明さ・ノイズ）を測る指標で、デザインの良し悪しを測る指標ではない。良い画面と悪い画面が分かれないため、CI の合否には使わない。デザインの評価には、UI の画面で学習したモデル（UIClip）を、同じ内容で配置だけを変えた校正セットで試す必要がある。 UIClip（デザイン用の校正セット 4 対 4、良い配置は色と余白を変えた 4 枚、悪い配置は要素を乱した 4 枚）では、良い画面が 0.403 から 0.483、悪い画面が 0.068 から 0.119 となり、分かれた。ただし悪い画面は要素をばらまいた極端なもので、配置の小さな欠点（一行のずれ、弱いコントラスト）はまだ試していない。閾値と CI への接続は、その校正の後に決める。 小さな欠点の校正（良い配置 4 枚と、一行のずれ・弱いコントラスト・余白の欠如・文字の大きさの不揃い）では、UIClip は分けられなかった。良い画面が 0.403 から 0.483、悪い画面が 0.359 から 0.489 で、悪い画面の 3 枚は良い画面の範囲に入った。よって UIClip は、小さな欠点の判定には使わない。小さな欠点は、描画の座標と色の値から直接計算する検査（配置のずれ、WCAG のコントラスト比、余白、文字の大きさの一致）で確かめる。ライセンスは、pyiqa 自体を非商用の目的で使うという条件として扱い、この判定の理由にはしない。
- 機械的なデザイン検査（実装済み）: `tools/gui/design_checks.py` が、撮った画面（PNG）と UI Automation の状態（JSON）から、次の違反を見つけます。
  - 文字のコントラスト（既定 4.5:1 未満で違反）。
  - 文字要素の重なり。
  - 画面からのはみ出し。
  - 文字の最小の高さ（既定 12px 未満で違反）。
- 機械的なデザイン検査の実行: GUI の CI（`.github/workflows/gui-checks.yml`）で、画面の撮影（`tools/gui/capture_gui.sh`）の後に実行します。AI モデルも鍵も使いません。違反があれば終了コード 1 で失敗し、使い方の誤りは終了コード 2 になります。
- UI Automation の木構造: 実装済みです（`RootProvider`・`ElementProvider`）。Windows での動作は未確認のため、Windows の CI で確かめます（詳しくは「実装の状況」節）。

