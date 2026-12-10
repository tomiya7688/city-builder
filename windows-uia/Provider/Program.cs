// Windows の UI Automation に、ゲームの状態ファイルの内容を名前として公開する最小のプロバイダ
using System.Windows.Forms;

namespace CityBuilder.Uia;

/*
{
  "責務": {
    "Program": "UIA のプロバイダを起動し、指定された窓と状態ファイルで公開する"
  }
}
*/
internal static class Program
{
    // 起動の引数: 状態ファイルの場所（省略時は環境変数 CITY_BUILDER_UIA_STATE）
    [STAThread]
    private static void Main(string[] args)
    {
        var path = args.Length > 0 ? args[0] : Environment.GetEnvironmentVariable("CITY_BUILDER_UIA_STATE") ?? "";
        ApplicationConfiguration.Initialize();
        Application.Run(new ProviderForm(new StateFile(path)));
    }
}
