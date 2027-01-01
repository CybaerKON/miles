using Microsoft.UI.Xaml.Controls;
using TripBook.Models;

namespace TripBook.Pages;

public sealed partial class NewTripDialog : ContentDialog
{
    public Trip? Result { get; private set; }

    public NewTripDialog()
    {
        InitializeComponent();
        Title = Localization.L.T("plan.new");
        PrimaryButtonText = Localization.L.T("common.save");
        SecondaryButtonText = Localization.L.T("common.cancel");
        PrimaryButtonClick += OnSave;
    }

    void OnSave(ContentDialog sender, ContentDialogButtonClickEventArgs args)
    {
        var title = TbTitle.Text.Trim();
        if (title.Length == 0) { args.Cancel = true; return; }
        var start = TbStart.Text.Trim();
        if (!System.Text.RegularExpressions.Regex.IsMatch(start, @"^\d{4}-\d{2}-\d{2}$"))
        { args.Cancel = true; return; }
        var end = TbEnd.Text.Trim();
        Result = new Trip
        {
            Id = Guid.NewGuid().ToString("N"),
            Title = title,
            DateStart = start,
            DateEnd = end.Length == 10 ? end : null,
            CreatedAt = DateTime.Now.ToString("yyyy-MM-dd'T'HH:mm:sszzz"),
            UpdatedAt = DateTime.Now.ToString("yyyy-MM-dd'T'HH:mm:sszzz"),
            Days = new List<Day>(),
        };
    }
}
