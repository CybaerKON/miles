using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using TripBook.Models;

namespace TripBook.Pages;

public sealed partial class NewTripDialog : ContentDialog
{
    public Trip? Result { get; private set; }

    public NewTripDialog()
    {
        InitializeComponent();
        var L = Localization.L.T;
        Title = L("plan.new");
        PrimaryButtonText = L("common.save");
        SecondaryButtonText = L("common.cancel");
        TbTitle.Header = L("plan.title");
        TbTitle.PlaceholderText = L("plan.titleHint");
        DpStart.Header = L("plan.dateStart");
        DpStart.PlaceholderText = L("plan.pickDate");
        CbHasEnd.Content = L("plan.dateEnd");
        DpEnd.Header = L("plan.dateEnd");
        DpEnd.PlaceholderText = L("plan.pickDate");
        PrimaryButtonClick += OnSave;
    }

    void OnEndToggle(object sender, RoutedEventArgs e)
    {
        if (DpEnd == null) return;
        var on = CbHasEnd.IsChecked == true;
        DpEnd.IsEnabled = on;
        if (!on) DpEnd.Date = null;
    }

    void OnSave(ContentDialog sender, ContentDialogButtonClickEventArgs args)
    {
        var L = Localization.L.T;
        var title = TbTitle.Text.Trim();
        var start = DpStart.Date?.DateTime.Date;
        var end = CbHasEnd.IsChecked == true ? DpEnd.Date?.DateTime.Date : null;

        string? err = null;
        if (title.Length == 0) err = L("val.required");
        else if (title.Length > 100) err = L("plan.titleTooLong");
        else if (start == null) err = L("plan.pickDate");
        else if (CbHasEnd.IsChecked == true && end == null) err = L("plan.pickDate");
        else if (start != null && end != null && end < start) err = L("plan.dateOrder");

        if (err != null)
        {
            TxErr.Text = err;
            TxErr.Visibility = Visibility.Visible;
            args.Cancel = true;
            return;
        }

        Result = new Trip
        {
            Id = Guid.NewGuid().ToString("N"),
            Title = title,
            DateStart = start!.Value.ToString("yyyy-MM-dd"),
            DateEnd = end?.ToString("yyyy-MM-dd"),
            CreatedAt = DateTime.Now.ToString("yyyy-MM-dd'T'HH:mm:sszzz"),
            UpdatedAt = DateTime.Now.ToString("yyyy-MM-dd'T'HH:mm:sszzz"),
            Days = new List<Day>(),
        };
    }
}
