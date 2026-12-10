// ウィンドウの要素。名前に時刻、ヘルプに操作の案内、値に直前の結果を出す
using System.Windows.Automation;
using System.Windows.Automation.Provider;
using System.Windows.Forms;

namespace CityBuilder.Uia;

internal sealed class RootProvider(Form form, StateFile state) : IRawElementProviderSimple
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
}
