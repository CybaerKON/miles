using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using TripBook.Data;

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
        TxTitle.Text = Localization.L.T("tab.plans");
        TxNew.Text = Localization.L.T("plan.new");
        var n = TripList.SelectedItems.Count;
        TxDelete.Text = Localization.L.T("plan.batchDelete") + (n > 0 ? $" ({n})" : "");
        DeleteBtn.Visibility = n > 0 ? Visibility.Visible : Visibility.Collapsed;

        TripList.ItemsSource = TripStore.LoadAll().Select(t => new RowVM(
            t.Id, t.Title,
            $"{t.DateStart} – {t.DateEnd}",
            $"{t.Days.Count} 天 · {t.ItemCount} 条目 · 照片 {t.PhotoCount}",
            $"¥{t.TotalCost}")).ToList();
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

    void OnOpen(object sender, RoutedEventArgs e)
    {
        if (TripList.SelectedItem is not RowVM vm) return;
        Frame.Navigate(typeof(TripDetailPage), vm.Id);
    }
}
