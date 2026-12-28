// ウィンドウの要素。名前に時刻、ヘルプに操作の案内を出し、状態ファイルの要素を子として並べる
using System.Windows;
using System.Windows.Automation;
using System.Windows.Automation.Provider;
using System.Windows.Forms;

namespace CityBuilder.Uia;

/*
{
  "責務": {
    "RootProvider": "窓の要素を UIA に公開し、名前と案内を状態ファイルから読んで返す。状態ファイルの要素を子として並べ、子へのフォーカスを持つ"
  },
  "フィールド": {
    "form": "UIA が見つける対象の窓",
    "state": "状態ファイルの読み取り口"
  }
}
*/
internal sealed class RootProvider(Form form, StateFile state) : IRawElementProviderFragmentRoot
{
    public ProviderOptions ProviderOptions => ProviderOptions.ServerSideProvider;

    public IRawElementProviderSimple? HostRawElementProvider =>
        AutomationInteropProvider.HostProviderFromHandle(form.Handle);

    // 対応するパターンは持たない（最小構成）
    public object? GetPatternProvider(int patternId) => null;

    public object? GetPropertyValue(int propertyId)
    {
        var snapshot = state.Read();
        if (propertyId == AutomationElementIdentifiers.NameProperty.Id)
            return snapshot.Clock;
        if (propertyId == AutomationElementIdentifiers.HelpTextProperty.Id)
            return snapshot.Guide;
        if (propertyId == AutomationElementIdentifiers.ControlTypeProperty.Id)
            return ControlType.Window.Id;
        if (propertyId == AutomationElementIdentifiers.IsKeyboardFocusableProperty.Id)
            return false;
        return null;
    }

    // 窓の中でキーボードのフォーカスがある子要素の並び順。無ければ null
    public int? FocusedIndex { get; private set; }

    // 子要素にフォーカスを移す。範囲外の指定は無視する
    public void Focus(int index)
    {
        if (index < 0 || index >= state.Read().Elements.Count) return;
        FocusedIndex = index;
    }

    // 窓の中でキーボードのフォーカスがある子要素を返す。無ければ null
    public IRawElementProviderFragment? FocusedChild() => FocusedIndex is int i ? ChildAt(i) : null;

    // 窓の画面上の左上の位置。子要素の位置（窓の中の座標）を画面の座標へ直すのに使う
    public (double X, double Y) Origin => (form.Location.X, form.Location.Y);

    // 窓の子要素を、状態ファイルの並び順で一つ返す。範囲外は null
    public IRawElementProviderFragment? ChildAt(int index)
    {
        var elements = state.Read().Elements;
        if (index < 0 || index >= elements.Count)
            return null;
        return new ElementProvider(elements[index], index, this);
    }

    // 窓から移動する。子の先頭・末尾は状態ファイルの要素で決める
    public IRawElementProviderFragment? Navigate(NavigateDirection direction)
    {
        var count = state.Read().Elements.Count;
        return direction switch
        {
            NavigateDirection.FirstChild => ChildAt(0),
            NavigateDirection.LastChild => ChildAt(count - 1),
            _ => null,
        };
    }

    // 埋め込みの窓の根は持たない（この窓の中に別の窓は置かない）
    public IRawElementProviderSimple[]? GetEmbeddedFragmentRoots() => null;

    // 実行時の識別子。窓は固定の値を返す
    public int[]? GetRuntimeId() => [1];

    // 窓の位置は、フォームの位置から計算する
    public Rect BoundingRectangle => new(form.Location.X, form.Location.Y, form.Width, form.Height);

    public IRawElementProviderFragmentRoot FragmentRoot => this;

    // 要素を窓の座標から探す。最小構成では見つけない
    public IRawElementProviderFragment? ElementProviderFromPoint(double x, double y) => null;

    // 窓が持つフォーカスは無い
    public IRawElementProviderFragment? GetFocus() => FocusedChild();

    // 窓にフォーカスを渡す。窓自体は子の中の一つを選ばないので、フォーカスの位置は変えない
    public void SetFocus() { }
}
