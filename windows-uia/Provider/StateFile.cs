// ゲームが書く状態ファイル（JSON）を読む
using System.IO;
using System.Text.Json;

namespace CityBuilder.Uia;

// 状態ファイルの内容（ゲームの UiaState と同じキー）
/*
{
  "責務": {
    "UiaSnapshot": "状態ファイルの一回分の内容（時刻・案内・入力・結果・道路・区画・建物の数）"
  }
}
*/
internal sealed record UiaSnapshot(string Clock, string Guide, string Input, string Result, int Roads, int Plots, int Buildings);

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
                Number(root, "roads"), Number(root, "plots"), Number(root, "buildings"));
        }
        catch (Exception error) when (error is IOException or JsonException or UnauthorizedAccessException)
        {
            return new UiaSnapshot("", "", "", "", 0, 0, 0);
        }
    }

    private static string Text(JsonElement root, string key) =>
        root.TryGetProperty(key, out var value) && value.ValueKind == JsonValueKind.String ? value.GetString() ?? "" : "";

    private static int Number(JsonElement root, string key) =>
        root.TryGetProperty(key, out var value) && value.ValueKind == JsonValueKind.Number ? value.GetInt32() : 0;
}
