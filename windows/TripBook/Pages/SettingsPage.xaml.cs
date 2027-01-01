using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Windows.Storage.Pickers;
using TripBook.Data;

namespace TripBook.Pages;

public sealed partial class SettingsPage : Page
{
    bool _loading;

    public SettingsPage()
    {
        InitializeComponent();
        var L = Localization.L.T;
        _loading = true;
        TxTitle.Text = L("settings.title");
        GrpNotif.Text = L("settings.notify");
        TxAllowNotif.Text = L("settings.allowNotify");
        GrpLive.Text = L("settings.live");
        TxLivePush.Text = L("settings.livePush");
        TxLiveSub.Text = L("settings.livePushSub");
        TxLock.Text = L("settings.lockInfo");
        TxLockSub.Text = L("settings.lockInfoSub");
        GrpGeneral.Text = L("settings.general");
        TxLang.Text = L("settings.language");
        TxImportLang.Text = L("settings.importLang");
        TxTheme.Text = L("settings.theme");
        GrpAbout.Text = L("settings.about");
        TxAbout.Text = L("settings.about.body");

        var s = TripStore.LoadSettings();
        SwNotif.IsOn = !s.TryGetValue("notify", out var vn) || vn != "0";
        SwLive.IsOn = !s.TryGetValue("live", out var vl) || vl != "0";
        SwLock.IsOn = !s.TryGetValue("lock", out var vk) || vk != "0";
        SwNotif.Toggled += OnSwitch;
        SwLive.Toggled += OnSwitch;
        SwLock.Toggled += OnSwitch;

        for (var i = 0; i < CbTheme.Items.Count; i++)
            if (CbTheme.Items[i] is ComboBoxItem it)
                it.Content = i switch { 0 => L("settings.theme.system"), 1 => L("settings.theme.light"), _ => L("settings.theme.dark") };
        CbTheme.SelectedIndex = s.TryGetValue("theme", out var th) ? th switch { "light" => 1, "dark" => 2, _ => 0 } : 0;

        CbLang.Items.Clear();
        foreach (var a in Localization.L.Available)
            CbLang.Items.Add(new ComboBoxItem { Content = a.Name + (a.BuiltIn ? "" : "（导入）"), Tag = a.Code });
        var cur = CbLang.Items.OfType<ComboBoxItem>().FirstOrDefault(x => (string)x.Tag == Localization.L.Code);
        if (cur != null) CbLang.SelectedItem = cur;
        _loading = false;
    }

    void OnSwitch(object sender, RoutedEventArgs e)
    {
        if (_loading) return;
        var s = TripStore.LoadSettings();
        if (ReferenceEquals(sender, SwNotif)) s["notify"] = SwNotif.IsOn ? "1" : "0";
        else if (ReferenceEquals(sender, SwLive)) s["live"] = SwLive.IsOn ? "1" : "0";
        else if (ReferenceEquals(sender, SwLock)) s["lock"] = SwLock.IsOn ? "1" : "0";
        TripStore.SaveSettings(s);
    }

    void OnThemeChanged(object sender, SelectionChangedEventArgs e)
    {
        if (_loading) return;
        var mode = CbTheme.SelectedIndex switch { 1 => "light", 2 => "dark", _ => "system" };
        var s = TripStore.LoadSettings();
        s["theme"] = mode;
        TripStore.SaveSettings(s);
        if (App.MWindow?.Content is FrameworkElement fe)
            fe.RequestedTheme = mode switch { "light" => ElementTheme.Light, "dark" => ElementTheme.Dark, _ => ElementTheme.Default };
    }

    void OnBack(object sender, RoutedEventArgs e) => Frame.GoBack();

    void OnLangChanged(object sender, SelectionChangedEventArgs e)
    {
        if (_loading) return;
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
            CbLang.Items.Clear();
            foreach (var a in Localization.L.Available)
                CbLang.Items.Add(new ComboBoxItem { Content = a.Name + (a.BuiltIn ? "" : "（导入）"), Tag = a.Code });
            var sel = CbLang.Items.OfType<ComboBoxItem>().FirstOrDefault(x => (string)x.Tag == Localization.L.Code);
            if (sel != null) CbLang.SelectedItem = sel;
            var dlgOk = new ContentDialog
            {
                XamlRoot = Content.XamlRoot,
                Title = Localization.L.T("settings.importLangOk").Replace("{code}", code),
                Content = code,
                CloseButtonText = Localization.L.T("common.ok"),
            };
            _ = dlgOk.ShowAsync();
        }
        else
        {
            var dlgErr = new ContentDialog
            {
                XamlRoot = Content.XamlRoot,
                Title = Localization.L.T("settings.importLangFail"),
                Content = err,
                CloseButtonText = Localization.L.T("common.ok"),
            };
            _ = dlgErr.ShowAsync();
        }
    }
}
