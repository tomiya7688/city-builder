// 確認用の UIA クライアント。引数のプロセス番号のウィンドウを探し、名前と案内と種類を一行で表示する
using System.Windows.Automation;

namespace CityBuilder.UiaProbe;

/*
{
  "責務": {
    "Program": "起動したプロバイダの窓を UIA で探し、名前・案内・種類を表示する確認用のクライアント"
  }
}
*/
internal static class Program
{
    // 終了コード: 0 は見つかった、1 は見つからなかった
    private static int Main(string[] args)
    {
        var processId = args.Length > 0 ? int.Parse(args[0]) : -1;
        // 窓の起動を待つため、最大 60 回（約 30 秒）まで探し直す
        for (var attempt = 0; attempt < 60; attempt++)
        {
            var windows = AutomationElement.RootElement.FindAll(TreeScope.Children, Condition.TrueCondition);
            foreach (AutomationElement window in windows)
            {
                if (window.Current.ProcessId != processId) continue;
                Console.WriteLine($"name={window.Current.Name}");
                Console.WriteLine($"help={window.Current.HelpText}");
                Console.WriteLine($"type={window.Current.ControlType.ProgrammaticName}");
                // 窓の子要素を、名前・種類・矩形の順に一行ずつ表示する（木の公開を確かめるため）
                foreach (AutomationElement child in window.FindAll(TreeScope.Children, Condition.TrueCondition))
                {
                    var rect = child.Current.BoundingRectangle;
                    Console.WriteLine($"child={child.Current.Name}|{child.Current.ControlType.ProgrammaticName}|{rect.Width}x{rect.Height}");
                }
                // 子要素の矩形が、窓の矩形の中に入るかを表示する（位置の座標系を確かめるため）
                var windowRect = window.Current.BoundingRectangle;
                foreach (AutomationElement child in window.FindAll(TreeScope.Children, Condition.TrueCondition))
                {
                    if (child.Current.Name != "HUDの行") continue;
                    var c = child.Current.BoundingRectangle;
                    var inside = c.Left >= windowRect.Left && c.Top >= windowRect.Top
                        && c.Right <= windowRect.Right + 1 && c.Bottom <= windowRect.Bottom + 1;
                    Console.WriteLine($"inside={child.Current.Name}|{inside}");
                }
                // 入力欄にキーボードのフォーカスを移し、フォーカスが移ったかを表示する（フォーカスの確認のため）
                foreach (AutomationElement child in window.FindAll(TreeScope.Children, Condition.TrueCondition))
                {
                    if (child.Current.Name != "入力欄") continue;
                    child.SetFocus();
                    Thread.Sleep(200);
                    Console.WriteLine($"focus={child.Current.Name}|{child.Current.HasKeyboardFocus}");
                }
                // 子要素の名前が空でないかを確かめる。名前の無い要素は読み上げられないため、一つでもあれば失敗（終了コード 1）とする
                var emptyNames = 0;
                foreach (AutomationElement child in window.FindAll(TreeScope.Children, Condition.TrueCondition))
                {
                    if (string.IsNullOrEmpty(child.Current.Name)) emptyNames++;
                }
                Console.WriteLine($"emptyname={(emptyNames == 0 ? "OK" : "NG")}|{emptyNames}");
                return emptyNames == 0 ? 0 : 1;
            }
            Thread.Sleep(500);
        }
        Console.WriteLine("not found");
        return 1;
    }
}
