// 状態ファイルの role（文字列）を UIA の ControlType に対応づける
using System.Windows.Automation;

namespace CityBuilder.Uia;

/*
{
  "責務": {
    "RoleMap": "状態ファイルの role を UIA の ControlType の Id に変換する"
  }
}
*/
internal static class RoleMap
{
    /*
    {
      "責務": {
        "ToControlTypeId": "role から ControlType の Id を返す"
      },
      "処理": "text は Text、edit は Edit に対応づけ、それ以外は Text とする",
      "引数": {
        "role": "状態ファイルの role（\"text\" または \"edit\"）"
      },
      "戻り値": "ControlType の Id（int）"
    }
    */
    public static int ToControlTypeId(string role) => role switch
    {
        "text" => ControlType.Text.Id,
        "edit" => ControlType.Edit.Id,
        _ => ControlType.Text.Id,
    };
}
