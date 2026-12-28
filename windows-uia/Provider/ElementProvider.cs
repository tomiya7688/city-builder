// 状態ファイルの要素一つを UIA に公開する。名前と種別（role）を状態ファイルから返し、窓の子として並ぶ
using System.Windows;
using System.Windows.Automation;
using System.Windows.Automation.Provider;

namespace CityBuilder.Uia;

/*
{
  "責務": {
    "ElementProvider": "状態ファイルの要素一つを窓の子要素として UIA に公開し、名前・種別・兄弟の並びを返す"
  },
  "フィールド": {
    "info": "要素の役割（Role）と名前（Name）",
    "index": "窓の中の並び順（0 始まり）",
    "root": "窓の要素。親の移動と兄弟の数に使う"
  }
}
*/
internal sealed class ElementProvider(UiaElementInfo info, int index, RootProvider root) : IRawElementProviderFragment
{
    public ProviderOptions ProviderOptions => ProviderOptions.ServerSideProvider;

    // 親のプロバイダは持たない（ウィンドウの子として扱われる）
    public IRawElementProviderSimple? HostRawElementProvider => null;

    // 対応するパターンは持たない（最小構成）
    public object? GetPatternProvider(int patternId) => null;

    public object? GetPropertyValue(int propertyId)
    {
        if (propertyId == AutomationElementIdentifiers.NameProperty.Id)
            return info.Name;
        if (propertyId == AutomationElementIdentifiers.ControlTypeProperty.Id)
            return RoleMap.ToControlTypeId(info.Role);
        if (propertyId == AutomationElementIdentifiers.IsKeyboardFocusableProperty.Id)
            return true;
        if (propertyId == AutomationElementIdentifiers.HasKeyboardFocusProperty.Id)
            return root.FocusedIndex == index;
        return null;
    }

    // 親・兄弟への移動を返す。子は持たないので、子への移動は null
    public IRawElementProviderFragment? Navigate(NavigateDirection direction)
    {
        // 直前の要素（兄弟）と次の要素を、窓の要素の一覧から探す
        switch (direction)
        {
            case NavigateDirection.Parent:
                return root;
            case NavigateDirection.NextSibling:
                return root.ChildAt(index + 1);
            case NavigateDirection.PreviousSibling:
                return root.ChildAt(index - 1);
            default:
                return null;
        }
    }

    // 埋め込みの窓の根は持たない（この窓の中に別の窓は置かない）
    public IRawElementProviderSimple[]? GetEmbeddedFragmentRoots() => null;

    // 実行時の識別子。窓の中の並び順から作る
    public int[]? GetRuntimeId() => [2, index];

    // 状態ファイルの位置（窓の中の座標）を窓の原点で画面の座標に直し、大きさと合わせて矩形を返す。幅か高さが 0 以下の時は、空の矩形を返す
    public Rect BoundingRectangle =>
        info.Width > 0 && info.Height > 0
            ? new Rect(root.Origin.X + info.X, root.Origin.Y + info.Y, info.Width, info.Height)
            : Rect.Empty;

    public IRawElementProviderFragmentRoot FragmentRoot => root;

    // この要素にキーボードのフォーカスを移す
    public void SetFocus() => root.Focus(index);
}
