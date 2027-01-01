using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;
using TripBook.Data;
using TripBook.Models;
using TripBook.Util;
using Windows.Storage.Pickers;

namespace TripBook.Pages;

public sealed partial class MinePage : Page
{
    public MinePage()
    {
        InitializeComponent();
        Fill();
    }

    void Fill()
    {
        var L = Localization.L.T;
        var s = TripStore.LoadSettings();
        if (!s.TryGetValue("account_id", out var acct) || acct.Length == 0)
        {
            acct = Guid.NewGuid().ToString("N")[..12];
            s["account_id"] = acct;
            TripStore.SaveSettings(s);
        }
        string Get(string k) => s.TryGetValue(k, out var v) ? v : "";

        TxTitle.Text = L("tab.mine");
        GrpAccount.Text = L("mine.account");
        TxName.Text = Get("p_name").Length > 0 ? Get("p_name") : L("mine.traveler");
        TxAccount.Text = $"{L("mine.accountId")}：{acct}";
        TxSync.Text = L("mine.synced");

        GrpData.Text = L("my.data");
        BtnImport.Content = $"{L("data.import")}（{L("data.importHint")}）";
        BtnExportSelected.Content = $"{L("data.exportSelected")}（.tripbook）";
        BtnExportAll.Content = $"{L("data.exportAll")}";
        BtnBackends.Content = $"{L("sync.title")} · {L("sync.rowDesc")}";

        GrpProfile.Text = L("profile.title");
        TxBasicTitle.Text = L("profile.basic");
        TxBasic.Text = JoinOrEmpty("p_name", "p_age", "p_height", "p_weight");
        TxHealthTitle.Text = L("profile.health");
        TxHealth.Text = JoinOrEmpty("p_allergies", "p_blood");
        TxEmergencyTitle.Text = L("profile.emergency");
        TxEmergency.Text = JoinOrEmpty("p_c1", "p_c2");
        TxLockInfo.Text = L("profile.lockNote");

        GrpOther.Text = L("settings.general");
        TxSettings.Text = L("settings.title");
        TxSettingsSub.Text = $"{L("settings.notify")} · {L("settings.live")} · {L("settings.general")} · {L("settings.language")} · {L("settings.about")}";
    }

    static string JoinOrEmpty(params string[] keys)
    {
        var s = TripStore.LoadSettings();
        var parts = keys.Select(k => s.TryGetValue(k, out var v) ? v : "").Where(v => v.Length > 0).ToList();
        return parts.Count > 0 ? string.Join(" · ", parts) : Localization.L.T("profile.empty");
    }

    // ── 导入 ──
    async void OnImport(object sender, RoutedEventArgs e)
    {
        var picker = new FileOpenPicker();
        WinRT.Interop.InitializeWithWindow.Initialize(picker, WinRT.Interop.WindowNative.GetWindowHandle(App.MWindow));
        foreach (var ext in new[] { ".tripbook", ".json", ".zip" }) picker.FileTypeFilter.Add(ext);
        var file = await picker.PickSingleFileAsync();
        if (file == null) return;
        var imported = TripStore.ImportFile(file.Path);
        var dlg = new ContentDialog
        {
            XamlRoot = Content.XamlRoot,
            Title = imported.Count > 0 ? Localization.L.T("data.importOk").Replace("{n}", imported.Count.ToString()) : Localization.L.T("data.importFail"),
            Content = imported.Count > 0 ? string.Join("\n", imported.Select(t => "· " + t.Title)) : Localization.L.T("data.importFail"),
            CloseButtonText = Localization.L.T("common.ok"),
        };
        _ = dlg.ShowAsync();
    }

    // ── 导出所选 ──
    async void OnExportSelected(object sender, RoutedEventArgs e)
    {
        var L = Localization.L.T;
        var trips = TripStore.LoadAll();
        if (trips.Count == 0)
        {
            var empty = new ContentDialog { XamlRoot = Content.XamlRoot, Title = L("data.exportSelected"), Content = L("plan.empty"), CloseButtonText = L("common.ok") };
            _ = empty.ShowAsync();
            return;
        }
        var checks = new List<(Trip Trip, CheckBox Box)>();
        var list = new StackPanel { Spacing = 4, Width = 420 };
        list.Children.Add(new TextBlock { Text = L("data.selectExportHint"), FontSize = 11.5, Foreground = new SolidColorBrush(Windows.UI.Color.FromArgb(255, 0x8A, 0x86, 0x7C)), TextWrapping = TextWrapping.Wrap });
        foreach (var t in trips)
        {
            var cb = new CheckBox { Content = $"{t.Title}（{t.DateStart} – {t.DateEnd}）", Tag = t.Id };
            checks.Add((t, cb));
            list.Children.Add(cb);
        }
        var dialog = new ContentDialog
        {
            XamlRoot = Content.XamlRoot,
            Title = L("data.selectExportTitle"),
            Content = new ScrollViewer { Content = list, MaxHeight = 360, VerticalScrollBarVisibility = ScrollBarVisibility.Auto },
            PrimaryButtonText = L("data.exportSelected"),
            CloseButtonText = L("common.cancel"),
            DefaultButton = ContentDialogButton.Primary,
        };
        var result = await dialog.ShowAsync();
        if (result != ContentDialogResult.Primary) return;
        var picked = checks.Where(c => c.Box.IsChecked == true).Select(c => c.Trip).ToList();
        if (picked.Count == 0)
        {
            var warn = new ContentDialog { XamlRoot = Content.XamlRoot, Title = L("data.selectExportTitle"), Content = L("data.exportNeedPick"), CloseButtonText = L("common.ok") };
            _ = warn.ShowAsync();
            return;
        }
        await SaveBundleAsync(picked, picked.Count == 1 ? SanitizeName(picked[0].Title) : $"Miles-计划-{picked.Count}");
    }

    async void OnExportAll(object sender, RoutedEventArgs e)
    {
        var trips = TripStore.LoadAll();
        if (trips.Count == 0) return;
        await SaveBundleAsync(trips, "Miles-全部计划");
    }

    async Task SaveBundleAsync(List<Trip> trips, string suggestedName)
    {
        var picker = new FileSavePicker();
        WinRT.Interop.InitializeWithWindow.Initialize(picker, WinRT.Interop.WindowNative.GetWindowHandle(App.MWindow));
        picker.SuggestedFileName = suggestedName;
        picker.FileTypeChoices.Add("Miles 计划包", new List<string> { ".tripbook" });
        var file = await picker.PickSaveFileAsync();
        if (file == null) return;
        await Windows.Storage.FileIO.WriteBytesAsync(file, TripStore.ExportBundle(trips));
        var done = new ContentDialog
        {
            XamlRoot = Content.XamlRoot,
            Title = Localization.L.T("data.exportDone"),
            Content = trips.Count == 1
                ? Localization.L.T("data.exportOneDone").Replace("{name}", trips[0].Title)
                : $"{trips.Count}",
            CloseButtonText = Localization.L.T("common.ok"),
        };
        _ = done.ShowAsync();
    }

    static string SanitizeName(string name)
    {
        var invalid = Path.GetInvalidFileNameChars();
        var s = new string(name.Select(c => invalid.Contains(c) ? '_' : c).ToArray());
        return s.Length == 0 ? "trip" : s;
    }

    void OnBackends(object sender, RoutedEventArgs e)
    {
        var dlg = new ContentDialog
        {
            XamlRoot = Content.XamlRoot,
            Title = Localization.L.T("sync.title"),
            Content = Localization.L.T("sync.desc"),
            CloseButtonText = Localization.L.T("common.ok"),
        };
        _ = dlg.ShowAsync();
    }

    // ── 个人资料（三组可编辑 + 校验 + 持久化）──
    void OnEditBasic(object sender, RoutedEventArgs e) => ShowProfileDialog(0);
    void OnEditHealth(object sender, RoutedEventArgs e) => ShowProfileDialog(1);
    void OnEditEmergency(object sender, RoutedEventArgs e) => ShowProfileDialog(2);

    static SolidColorBrush Brush(uint rgb) => new(Windows.UI.Color.FromArgb(255, (byte)(rgb >> 16), (byte)((rgb >> 8) & 0xFF), (byte)(rgb & 0xFF)));

    (StackPanel Panel, TextBox Box, Func<bool> Valid) Field(string label, string value, Func<string, string> sanitize, Func<string, bool> valid, string errKey, bool singleLine = true)
    {
        var L = Localization.L.T;
        var box = new TextBox { Header = label, Text = value, AcceptsReturn = !singleLine };
        var err = new TextBlock
        {
            Text = L(errKey), Foreground = Brush(0xB3261E), FontSize = 11,
            TextWrapping = TextWrapping.Wrap, Visibility = Visibility.Collapsed, Margin = new Thickness(0, 2, 0, 0),
        };
        var guard = false;
        box.TextChanged += (_, _) =>
        {
            if (guard) return;
            var clean = sanitize(box.Text);
            if (clean != box.Text)
            {
                guard = true;
                var pos = box.SelectionStart;
                box.Text = clean;
                box.SelectionStart = Math.Min(pos, clean.Length);
                guard = false;
            }
            var ok = valid(box.Text);
            err.Visibility = ok ? Visibility.Collapsed : Visibility.Visible;
        };
        var sp = new StackPanel { Spacing = 2 };
        sp.Children.Add(box);
        sp.Children.Add(err);
        return (sp, box, () => valid(box.Text));
    }

    async void ShowProfileDialog(int group)
    {
        var L = Localization.L.T;
        var s = TripStore.LoadSettings();
        string Get(string k) => s.TryGetValue(k, out var v) ? v : "";

        var fields = new List<(string Key, TextBox Box, Func<bool> Valid)>();
        var panel = new StackPanel { Spacing = 8, Width = 380 };
        void Add(string key, string label, Func<string, string> sanitize, Func<string, bool> valid, string errKey)
        {
            var f = Field(label, Get(key), sanitize, valid, errKey);
            fields.Add((key, f.Box, f.Valid));
            panel.Children.Add(f.Panel);
        }

        string title;
        if (group == 0)
        {
            title = L("profile.basic");
            Add("p_name", L("profile.name"), x => x.Length > 50 ? x[..50] : x, _ => true, "val.tooLong");
            Add("p_age", L("profile.age"), x => InputRules.SanitizeInt(x, 3), InputRules.ValidAge, "val.age");
            Add("p_height", L("profile.height"), x => InputRules.SanitizeDecimal(x, 3, 2), InputRules.ValidHeight, "val.height");
            Add("p_weight", L("profile.weight"), x => InputRules.SanitizeDecimal(x, 3, 2), InputRules.ValidWeight, "val.weight");
        }
        else if (group == 1)
        {
            title = L("profile.health");
            Add("p_allergies", L("profile.allergies"), x => x.Length > 300 ? x[..300] : x, _ => true, "val.tooLong");
            Add("p_blood", L("profile.blood"), x => x.Length > 20 ? x[..20] : x, _ => true, "val.tooLong");
        }
        else
        {
            title = L("profile.emergency");
            Add("p_c1", L("profile.contact1"), InputRules.SanitizePhone, InputRules.ValidPhone, "val.phone");
            Add("p_c2", L("profile.contact2"), InputRules.SanitizePhone, InputRules.ValidPhone, "val.phone");
        }

        var dlg = new ContentDialog
        {
            XamlRoot = Content.XamlRoot,
            Title = title,
            Content = panel,
            PrimaryButtonText = L("common.save"),
            CloseButtonText = L("common.cancel"),
            DefaultButton = ContentDialogButton.Primary,
        };
        dlg.PrimaryButtonClick += (_, a) =>
        {
            if (fields.Any(f => !f.Valid()))
            {
                a.Cancel = true;
                return;
            }
            var cur = TripStore.LoadSettings();
            foreach (var f in fields) cur[f.Key] = f.Box.Text.Trim();
            TripStore.SaveSettings(cur);
        };
        var r = await dlg.ShowAsync();
        if (r == ContentDialogResult.Primary) Fill();
    }

    void OnSettings(object sender, RoutedEventArgs e) => Frame.Navigate(typeof(SettingsPage));
}
