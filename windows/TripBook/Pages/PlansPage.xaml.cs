using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using TripBook.Data;
using TripBook.Util;
using TripBook.Models;

namespace TripBook.Pages;

public sealed partial class PlansPage : Page
{
    public record RowVM(string Id, string Title, string Range, string Info, string Cost);

    public PlansPage()
    {
        InitializeComponent();
        Reload();
    }

    void Reload()
    {
        var L = Localization.L.T;
        TxTitle.Text = L("tab.plans");
        TxNew.Text = L("plan.new");
        TxHint.Text = L("data.selectExportHint");
        var n = TripList.SelectedItems.Count;
        TxDelete.Text = L("plan.batchDelete") + (n > 0 ? $" ({n})" : "");
        TxExport.Text = L("plan.exportSelected").Replace("{n}", n.ToString());
        DeleteBtn.Visibility = n > 0 ? Visibility.Visible : Visibility.Collapsed;
        ExportBtn.Visibility = n > 0 ? Visibility.Visible : Visibility.Collapsed;

        TripList.ItemsSource = TripStore.LoadAll().Select(t => new RowVM(
            t.Id, t.Title,
            $"{t.DateStart} – {t.DateEnd}",
            $"{t.Days.Count} {L("plan.days")} · {t.ItemCount} · {t.PhotoCount}",
            $"¥{Fmt.Money(t.TotalCost)}")).ToList();
    }

    void OnSelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        var L = Localization.L.T;
        var n = TripList.SelectedItems.Count;
        TxDelete.Text = L("plan.batchDelete") + (n > 0 ? $" ({n})" : "");
        TxExport.Text = L("plan.exportSelected").Replace("{n}", n.ToString());
        DeleteBtn.Visibility = n > 0 ? Visibility.Visible : Visibility.Collapsed;
        ExportBtn.Visibility = n > 0 ? Visibility.Visible : Visibility.Collapsed;
    }

    void OnAdd(object sender, RoutedEventArgs e)
    {
        var dlg = new NewTripDialog { XamlRoot = App.MWindow!.Content.XamlRoot! };
        _ = dlg.ShowAsync();
        dlg.Closed += (_, _) =>
        {
            if (dlg.Result == null) return;
            TripStore.Save(dlg.Result);
            Reload();
        };
    }

    void OnDelete(object sender, RoutedEventArgs e)
    {
        foreach (RowVM r in TripList.SelectedItems.Cast<RowVM>().ToList()) TripStore.Delete(r.Id);
        Reload();
    }

    async void OnExport(object sender, RoutedEventArgs e)
    {
        var selected = TripList.SelectedItems.Cast<RowVM>().Select(r => r.Id).ToList();
        if (selected.Count == 0) return;
        var trips = TripStore.LoadAll().Where(t => selected.Contains(t.Id)).ToList();
        if (trips.Count == 0) return;

        var picker = new Windows.Storage.Pickers.FileSavePicker();
        WinRT.Interop.InitializeWithWindow.Initialize(picker, WinRT.Interop.WindowNative.GetWindowHandle(App.MWindow));
        picker.SuggestedFileName = trips.Count == 1 ? SanitizeName(trips[0].Title) : $"Miles-计划-{trips.Count}";
        picker.FileTypeChoices.Add("Miles 计划包", new List<string> { ".tripbook" });
        var file = await picker.PickSaveFileAsync();
        if (file == null) return;
        var bytes = TripStore.ExportBundle(trips);
        await Windows.Storage.FileIO.WriteBytesAsync(file, bytes);

        var dlg = new ContentDialog
        {
            XamlRoot = Content.XamlRoot,
            Title = Localization.L.T("data.exportDone"),
            Content = trips.Count == 1
                ? Localization.L.T("data.exportOneDone").Replace("{name}", trips[0].Title)
                : $"{trips.Count}",
            CloseButtonText = Localization.L.T("common.ok"),
        };
        _ = dlg.ShowAsync();
    }

    static string SanitizeName(string name)
    {
        var invalid = Path.GetInvalidFileNameChars();
        var s = new string(name.Select(c => invalid.Contains(c) ? '_' : c).ToArray());
        return s.Length == 0 ? "trip" : s;
    }

    void OnOpen(object sender, RoutedEventArgs e)
    {
        if (TripList.SelectedItem is not RowVM vm) return;
        Frame.Navigate(typeof(TripDetailPage), vm.Id);
    }
}
