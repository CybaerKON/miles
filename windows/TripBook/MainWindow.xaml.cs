using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;

namespace TripBook;

public sealed partial class MainWindow : Window
{
    public MainWindow()
    {
        InitializeComponent();
        Nav.SelectionChanged += (_, _) =>
        {
            var tag = (Nav.SelectedItem as NavigationViewItem)?.Tag?.ToString();
            ContentFrame.Content = tag switch
            {
                "heatmap" => new Pages.HeatmapPage(),
                "mine" => new Pages.MinePage(),
                _ => new Pages.PlansPage(),
            };
        };
        Nav.SelectedItem = Nav.MenuItems[0];
    }
}
