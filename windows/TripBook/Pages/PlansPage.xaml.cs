using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using TripBook.Data;

namespace TripBook.Pages;

public sealed partial class PlansPage : Page
{
    private record Row(string Id, string Title, string Range, string CostText);

    public PlansPage()
    {
        InitializeComponent();
        Reload();
    }

    private void Reload()
    {
        TripList.ItemsSource = TripStore.LoadAll().Select(t => new Row(
            t.Id, t.Title, $"{t.DateStart} – {t.DateEnd}", $"¥{t.TotalCost}")).ToList();
        DeleteBtn.Visibility = TripList.SelectedItems.Count > 0 ? Visibility.Visible : Visibility.Collapsed;
    }

    private void OnAdd(object sender, RoutedEventArgs e)
    {
        // M1：新建计划对话框（标题 + 起止日期）
    }

    private void OnDelete(object sender, RoutedEventArgs e)
    {
        foreach (Row r in TripList.SelectedItems.Cast<Row>().ToList()) TripStore.Delete(r.Id);
        Reload();
    }

    private void OnOpen(object sender, RoutedEventArgs e) { /* M1：进入详情页 */ }
}
