// 隠れたウィンドウ。UI Automation からの WM_GETOBJECT に、ルートの要素を返す
using System.Windows.Automation;
using System.Windows.Automation.Provider;
using System.Windows.Forms;

namespace CityBuilder.Uia;

/*
{
  "責務": {
    "ProviderForm": "UIA が見つける対象の窓を持つ（閉じるまで表示を保つ）"
  }
}
*/
internal sealed class ProviderForm : Form
{
    private const int WmGetObject = 0x003D;
    private readonly RootProvider _root;

    public ProviderForm(StateFile state)
    {
        Text = "City Builder";
        Width = 960;
        Height = 540;
        _root = new RootProvider(this, state);
    }

    protected override void WndProc(ref Message m)
    {
        // UI Automation がこのウィンドウの要素を求めた時だけ、プロバイダを返す
        if (m.Msg == WmGetObject)
        {
            m.Result = AutomationInteropProvider.ReturnRawElementProvider(m.HWnd, m.WParam, m.LParam, _root);
            return;
        }
        base.WndProc(ref m);
    }
}
