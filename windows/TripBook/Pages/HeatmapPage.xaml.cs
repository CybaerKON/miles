using Microsoft.UI.Xaml.Controls;

namespace TripBook.Pages;

public sealed partial class HeatmapPage : Page
{
    public HeatmapPage() => InitializeComponent();

    private void OnChanged(object sender, SelectionChangedEventArgs e) { /* M2：触发聚合重绘 */ }
}
