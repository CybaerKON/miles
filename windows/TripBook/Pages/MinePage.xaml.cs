using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using TripBook.Data;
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
        TxTitle.Text = L("tab.mine");
        GrpAccount.Text = L("sync.backends");
        TxAccount.Text = "Arno · ID a3f9…c21（多端填同一 ID 即配对，无第三方登录）";
        TxSync.Text = "同步：WebDAV（坚果云等）· S3 兼容桶（OSS/COS/R2）· 夸克网盘 · 局域网点对点。应用零服务器，凭据存系统安全存储。M3 里程碑接入。";
        GrpData.Text = L("sync.backends");
        BtnImport.Content = L("data.import") + "（.tripbook.json）";
        BtnExportAll.Content = L("data.export") + "（全部计划 → 选定文件夹）";
        BtnBackends.Content = L("sync.backends") + " …";
        GrpProfile.Text = L("profile.title");
        TxBasic.Text = "基本信息：Arno · 28 岁 · 175 cm · 68 kg";
        TxHealth.Text = "健康信息：药物过敏 青霉素 · 血型 O";
        TxEmergency.Text = "紧急联系：家人电话 ×2";
        TxLockInfo.Text = "锁屏常驻紧急信息（意外时可快速展示以上资料，类似锁屏歌词常驻）——M3 分期实现。";
        GrpOther.Text = L("settings.general");
        TxSettings.Text = L("settings.title");
        TxSettingsSub.Text = $"{L("settings.notifications")} · {L("settings.liveActivities")} · {L("settings.general")} · {L("settings.language")} · {L("settings.about")}";
    }

    async void OnImport(object sender, RoutedEventArgs e)
    {
        var picker = new FileOpenPicker();
        WinRT.Interop.InitializeWithWindow.Initialize(picker, WinRT.Interop.WindowNative.GetWindowHandle(App.MWindow));
        picker.FileTypeFilter.Add(".json");
        var file = await picker.PickSingleFileAsync();
        if (file == null) return;
        var json = await Windows.Storage.FileIO.ReadTextAsync(file);
        var trip = TripStore.Import(json);
        var dlg = new ContentDialog
        {
            XamlRoot = Content.XamlRoot,
            Title = trip != null ? "导入成功" : "导入失败",
            Content = trip != null ? $"已导入：{trip.Title}" : "文件无法解析为旅行计划",
            CloseButtonText = "好",
        };
        _ = dlg.ShowAsync();
    }

    async void OnExportAll(object sender, RoutedEventArgs e)
    {
        var picker = new FolderPicker();
        WinRT.Interop.InitializeWithWindow.Initialize(picker, WinRT.Interop.WindowNative.GetWindowHandle(App.MWindow));
        picker.FileTypeFilter.Add("*");
        var folder = await picker.PickSingleFolderAsync();
        if (folder == null) return;
        var n = 0;
        foreach (var t in TripStore.LoadAll())
        {
            var f = await folder.CreateFileAsync($"{t.Title}-{t.Id[..8]}.tripbook.json", Windows.Storage.CreationCollisionOption.ReplaceExisting);
            await Windows.Storage.FileIO.WriteTextAsync(f, TripStore.Export(t));
            n++;
        }
        var dlg = new ContentDialog { XamlRoot = Content.XamlRoot, Title = "导出完成", Content = $"已导出 {n} 个计划（跨端可导入）", CloseButtonText = "好" };
        _ = dlg.ShowAsync();
    }

    void OnBackends(object sender, RoutedEventArgs e)
    {
        var dlg = new ContentDialog
        {
            XamlRoot = Content.XamlRoot,
            Title = "同步后端（M3 里程碑）",
            Content = "计划支持：WebDAV（坚果云等）/ S3 兼容桶（OSS、COS、R2）/ 夸克网盘 / 局域网点对点。\n凭据存于系统安全存储，不经任何第三方服务器；应用本身零服务器。",
            CloseButtonText = "好",
        };
        _ = dlg.ShowAsync();
    }

    void OnSettings(object sender, RoutedEventArgs e) => Frame.Navigate(typeof(SettingsPage));
}
