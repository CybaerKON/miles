using Microsoft.UI.Xaml;

namespace TripBook;

public partial class App : Application
{
    public static MainWindow? MWindow { get; private set; }

    public App() => InitializeComponent();

    protected override void OnLaunched(Microsoft.UI.Xaml.LaunchActivatedEventArgs args)
    {
        Localization.L.Init();
        MWindow = new MainWindow();
        MWindow.Activate();
    }
}
