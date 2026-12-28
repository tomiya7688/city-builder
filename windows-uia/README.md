# Windows UIA プロバイダとプローブ

## 概要

`windows-uia` は、City Builder の窓を Windows の UI Automation（UIA）に公開するための小さな仕組みです。支援技術や自動試験のクライアントが、窓の名前・案内文・子要素・キーボードフォーカスを読めるようにします。

- `Provider/`: C# .NET 8 で書かれた UIA プロバイダです。窓の要素（`RootProvider.cs`）と子要素（`ElementProvider.cs`）を UIA に公開します。名前には時刻、案内文には操作の案内を出し、子要素は状態ファイルから並べます。
- `Probe/`: UIA のクライアントとして動く確認用のプログラムです。引数にプロセス番号を受け取り、そのプロセスの窓を探して次の点を表示します。
  - 窓の名前・案内文・種類
  - 子要素の名前・種類・矩形（幅と高さ）
  - 「HUDの行」が窓の矩形の中に入るか（`inside=`）
  - 「入力欄」にキーボードフォーカスを移し、移ったか（`focus=`）

  窓が見つかるまで約 30 秒、探し直します。見つからなければ `not found` を表示し、終了コード 1 で終わります。

## ビルド

.NET 8 SDK が必要です。Windows 上で次のコマンドを実行します。

```
cd windows-uia
$HOME/.dotnet/dotnet build Provider -c Release
$HOME/.dotnet/dotnet build Probe -c Release
```

## 動作確認の状態

**この環境では、まだ Windows 上で実行していません。** この環境には Windows の機械がないため、確認はビルドが通ることだけです。窓の出現、UIA からの木の見え方、矩形の座標、フォーカスの移動は、Windows 上で実際に動かすまで確かめられていません。

## 注意

- このファイルは説明だけを書いています。ソースの挙動は `Provider/` と `Probe/` の本体を正本としてください。
- 確認の結果が必要になったら、Windows の機械で Provider を起動し、その窓のプロセス番号を Probe に渡して実行してください。
