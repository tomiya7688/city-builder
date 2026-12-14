// ゲームが書く状態ファイル（JSON）を読む
using System.IO;
using System.Text.Json;

namespace CityBuilder.Uia;

// 状態ファイルの内容（ゲームの UiaState と同じキー）
/*
{
  "責務": {
    "UiaElementInfo": "状態ファイルの elements 配列の一要素（役割・名前・位置と大きさ）"
  },
  "フィールド": {
    "X": "左上の x 座標（画面上のピクセル、無い時は 0）",
    "Y": "左上の y 座標（画面上のピクセル、無い時は 0）",
    "Width": "幅（ピクセル、無い時は 0）",
    "Height": "高さ（ピクセル、無い時は 0）"
  }
}
*/
internal sealed record UiaElementInfo(string Role, string Name, int X = 0, int Y = 0, int Width = 0, int Height = 0);

/*
{
  "責務": {
    "UiaSnapshot": "状態ファイルの一回分の内容（時刻・案内・入力・結果・道路・区画・建物の数・要素一覧）"
  }
}
*/
internal sealed record UiaSnapshot(string Clock, string Guide, string Input, string Result, int Roads, int Plots, int Buildings, IReadOnlyList<UiaElementInfo> Elements);

/*
{
  "責務": {
    "StateFile": "状態ファイルを読み、UIA に渡す内容を返す（壊れた内容は前の内容を使う）"
  }
}
*/
internal sealed class StateFile(string path)
{
    // 読めない時（まだ無い、途中の書き込み）は、空の内容を返す
    public UiaSnapshot Read()
    {
        try
        {
            using var doc = JsonDocument.Parse(File.ReadAllText(path));
            var root = doc.RootElement;
            return new UiaSnapshot(
                Text(root, "clock"), Text(root, "guide"), Text(root, "input"), Text(root, "result"),
                Number(root, "roads"), Number(root, "plots"), Number(root, "buildings"),
                Elements(root));
        }
        catch (Exception error) when (error is IOException or JsonException or UnauthorizedAccessException)
        {
            return new UiaSnapshot("", "", "", "", 0, 0, 0, Array.Empty<UiaElementInfo>());
        }
    }

    private static string Text(JsonElement root, string key) =>
        root.TryGetProperty(key, out var value) && value.ValueKind == JsonValueKind.String ? value.GetString() ?? "" : "";

    private static int Number(JsonElement root, string key) =>
        root.TryGetProperty(key, out var value) && value.ValueKind == JsonValueKind.Number ? value.GetInt32() : 0;

    // 数値のキーを読む。無い・数値でない・整数に収まらない時は 0 を返す
    private static int Int(JsonElement item, string key)
    {
        try
        {
            return item.TryGetProperty(key, out var value) && value.ValueKind == JsonValueKind.Number ? value.GetInt32() : 0;
        }
        catch (Exception error) when (error is FormatException or InvalidOperationException)
        {
            return 0;
        }
    }

    // "elements" 配列を読む。配列でない時は空の一覧、role か name が無い（文字列でない）要素は飛ばす。位置と大きさは無ければ 0
    private static IReadOnlyList<UiaElementInfo> Elements(JsonElement root)
    {
        var list = new List<UiaElementInfo>();
        if (!root.TryGetProperty("elements", out var array) || array.ValueKind != JsonValueKind.Array)
        {
            return list;
        }

        foreach (var item in array.EnumerateArray())
        {
            // オブジェクトでない要素、キーが欠けた要素は、落とさず飛ばす
            if (item.ValueKind != JsonValueKind.Object
                || !item.TryGetProperty("role", out var role) || role.ValueKind != JsonValueKind.String
                || !item.TryGetProperty("name", out var name) || name.ValueKind != JsonValueKind.String)
            {
                continue;
            }

            list.Add(new UiaElementInfo(
                role.GetString() ?? "", name.GetString() ?? "",
                Int(item, "x"), Int(item, "y"), Int(item, "width"), Int(item, "height")));
        }

        return list;
    }
}
