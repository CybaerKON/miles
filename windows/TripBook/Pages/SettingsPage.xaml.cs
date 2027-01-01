using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Windows.Storage.Pickers;
using TripBook.Data;

namespace TripBook.Pages;

public sealed partial class SettingsPage : Page
{
    public SettingsPage()
    {
        InitializeComponent();
        var L = Localization.L.T;
        TxTitle.Text = L("settings.title");
        GrpNotif.Text = L("settings.notifications");
        TxAllowNotif.Text = L("settings.allowNotifications");
        GrpLive.Text = L("settings.liveActivities");
        TxLivePush.Text = L("settings.livePush");
        TxLiveSub.Text = "Android：Live Updates（16+）+ 厂商通道分期；iOS：ActivityKit 灵动岛；鸿蒙：实况窗；桌面端无此能力（自动隐藏）";
        TxLock.Text = "锁屏常驻紧急信息";
        TxLockSub.Text = "过敏史 · 紧急联系人 · 照片";
        GrpGeneral.Text = L("settings.general");
        TxLang.Text = L("settings.language");
        TxImportLang.Text = L("settings.importLang");
        TxTheme.Text = L("settings.theme");
        GrpAbout.Text = L("settings.about");
        TxAbout.Text = L("settings.about.body");

        foreach (var a in Localization.L.Available)
            CbLang.Items.Add(new ComboBoxItem { Content = a.Name + (a.BuiltIn ? "" : "（导入）"), Tag = a.Code });
        var cur = CbLang.Items.OfType<ComboBoxItem>().FirstOrDefault(x => (string)x.Tag == Localization.L.Code);
        if (cur != null) CbLang.SelectedItem = cur;
    }

    void OnBack(object sender, RoutedEventArgs e) => Frame.GoBack();

    void OnLangChanged(object sender, SelectionChangedEventArgs e)
    {
        if (CbLang.SelectedItem is not ComboBoxItem it) return;
        var code = (string)it.Tag;
        if (code != Localization.L.Code) Localization.L.Set(code);
    }

    async void OnImportLang(object sender, RoutedEventArgs e)
    {
        var picker = new FileOpenPicker();
        WinRT.Interop.InitializeWithWindow.Initialize(picker, WinRT.Interop.WindowNative.GetWindowHandle(App.MWindow));
        picker.FileTypeFilter.Add(".json");
        var file = await picker.PickSingleFileAsync();
        if (file == null) return;
        var ok = Localization.L.ImportPack(file.Path, out var code, out var err);
        if (ok)
        {
            // 刷新语言下拉并选中新包
            var idx = CbLang.SelectedIndex;
            var items = CbLang.Items.OfType<ComboBoxItem>().ToList();
            CbLang.Items.Clear();
            foreach (var a in Localization.L.Available)
                CbLang.Items.Add(new ComboBoxItem { Content = a.Name + (a.BuiltIn ? "" : "（导入）"), Tag = a.Code });
            var sel = CbLang.Items.OfType<ComboBoxItem>().FirstOrDefault(x => (string)x.Tag == Localization.L.Code);
            if (sel != null) CbLang.SelectedItem = sel;
            _ = idx;
            var dlgOk = new ContentDialog { XamlRoot = Content.XamlRoot, Title = "导入成功", Content = $"语言包：{code}", CloseButtonText = "好" };
            _ = dlgOk.ShowAsync();
        }
        else
        {
            var dlgErr = new ContentDialog { XamlRoot = Content.XamlRoot, Title = "导入失败", Content = err, CloseButtonText = "好" };
            _ = dlgErr.ShowAsync();
        }
    }
}
