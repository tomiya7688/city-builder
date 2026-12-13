// 状態ファイルの要素一つを UIA に公開する。名前と種別（role）を状態ファイルから返す
using System.Windows.Automation;
using System.Windows.Automation.Provider;

namespace CityBuilder.Uia;

/*
{
  "責務": {
    "ElementProvider": "状態ファイルの要素一つを子要素として UIA に公開し、名前と種別を返す"
  },
  "フィールド": {
    "info": "要素の役割（Role）と名前（Name）"
  }
}
*/
internal sealed class ElementProvider(UiaElementInfo info) : IRawElementProviderSimple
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
            return false;
        return null;
    }
}
