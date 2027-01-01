using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;

namespace TripBook;

public sealed partial class MainWindow : Window
{
    public MainWindow()
    {
        InitializeComponent();
        Title = "Miles 万里";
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
        Localization.L.Changed += RefreshNavLabels;
        RefreshNavLabels();
    }

    void RefreshNavLabels()
    {
        var labels = new[] { Localization.L.T("tab.plans"), Localization.L.T("tab.heatmap"), Localization.L.T("tab.mine") };
        for (var i = 0; i < Nav.MenuItems.Count && i < 3; i++)
            if (Nav.MenuItems[i] is NavigationViewItem it) it.Content = labels[i];
    }
}
