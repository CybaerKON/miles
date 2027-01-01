using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;
using Microsoft.UI.Xaml.Media.Imaging;
using Windows.System;
using TripBook.Data;
using TripBook.Models;

namespace TripBook.Pages;

/// R9-R15：概览（分类预算自动加和）+ 逐日条 + 迷你日历 + 当天条目（三点菜单编辑/删除）。
public sealed partial class TripDetailPage : Page
{
    Trip _trip = null!;
    string _selDate = "";

    public TripDetailPage()
    {
        InitializeComponent();
        TxExport.Text = Localization.L.T("data.export");
        TxAdd.Text = Localization.L.T("entry.add");
    }

    protected override void OnNavigatedTo(Microsoft.UI.Xaml.Navigation.NavigationEventArgs e)
    {
        _trip = TripStore.Load(e.Parameter.ToString()!)!;
        _selDate = DateTime.Now.ToString("yyyy-MM-dd");
        if (string.CompareOrdinal(_selDate, _trip.DateStart) < 0) _selDate = _trip.DateStart;
        Rebuild();
    }

    void Rebuild()
    {
        TxTitle.Text = _trip.Title;
        RootPanel.Children.Clear();
        RootPanel.Children.Add(BuildOverview());
        RootPanel.Children.Add(BuildDayChips());
        RootPanel.Children.Add(BuildCalendar());
        RootPanel.Children.Add(BuildDayHeader());
        RootPanel.Children.Add(BuildEntries());
    }

    // ── 概览 ──
    UIElement BuildOverview()
    {
        var sums = new Dictionary<EntryKind, long>();
        foreach (var (_, it) in _trip.SortedItems())
            sums[it.Kind] = sums.GetValueOrDefault(it.Kind) + it.Cost;

        var card = new Border
        {
            Background = new SolidColorBrush(Microsoft.UI.Colors.White),
            CornerRadius = new CornerRadius(10),
            Padding = new Thickness(14),
            BorderBrush = new SolidColorBrush(Color(0xFFE4E2DC)),
            BorderThickness = new Thickness(1),
        };
        var sp = new StackPanel { Spacing = 4 };
        sp.Children.Add(new TextBlock { Text = Localization.L.T("overview.title"), FontSize = 12, Foreground = ColorBrush(0xFF8A867C) });

        foreach (var (kind, glyph) in new[] {
            (EntryKind.Transport, "\uE839"), (EntryKind.Activity, "\uE7B3"),
            (EntryKind.Meal, "\uE7D8"), (EntryKind.Other, "\uE8A5") })
        {
            var row = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 10, Padding = new Thickness(0, 3, 0, 3) };
            row.Children.Add(new FontIcon { Glyph = glyph, FontSize = 13, Foreground = ColorBrush(0xFF57544D) });
            row.Children.Add(new TextBlock { Text = KindName(kind), Foreground = ColorBrush(0xFF57544D), FontSize = 12.5,
                VerticalAlignment = VerticalAlignment.Center, HorizontalAlignment = HorizontalAlignment.Left,
                Margin = new Thickness(0, 0, 0, 0), Width = 120 });
            var amount = new TextBlock { Text = $"¥{sums.GetValueOrDefault(kind)}", FontSize = 12.5,
                HorizontalAlignment = HorizontalAlignment.Right };
            var grid = new Grid { ColumnDefinitions = { new ColumnDefinition(), new ColumnDefinition { Width = new GridLength(1, GridUnitType.Auto) } } };
            grid.Children.Add(row);
            Grid.SetColumn(amount, 1);
            grid.Children.Add(amount);
            sp.Children.Add(grid);
        }
        sp.Children.Add(new Microsoft.UI.Xaml.Controls.HorizontalDivider { Margin = new Thickness(0, 6, 0, 6) });
        var total = new Grid { ColumnDefinitions = { new ColumnDefinition(), new ColumnDefinition { Width = new GridLength(1, GridUnitType.Auto) } } };
        total.Children.Add(new TextBlock { Text = Localization.L.T("overview.total"), FontWeight = Microsoft.UI.Text.FontWeights.SemiBold, FontSize = 13.5 });
        var tb = new TextBlock { Text = $"¥{_trip.TotalCost}", FontSize = 16, FontWeight = Microsoft.UI.Text.FontWeights.SemiBold, Foreground = ColorBrush(0xFFA63D2A) };
        Grid.SetColumn(tb, 1);
        total.Children.Add(tb);
        sp.Children.Add(total);
        sp.Children.Add(new TextBlock
        {
            Text = $"{_trip.Days.Count} 天 · {_trip.ItemCount} 条目 · 照片 {_trip.PhotoCount}",
            FontSize = 11, Foreground = ColorBrush(0xFF8A867C), Margin = new Thickness(0, 5, 0, 0),
        });
        card.Child = sp;
        return card;
    }

    // ── 逐日 chips ──
    UIElement BuildDayChips()
    {
        var dates = _trip.Days.Select(d => d.Date).Distinct().OrderBy(x => x).ToList();
        var sp = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 6 };
        foreach (var d in dates)
        {
            var isSel = d == _selDate;
            var b = new Button
            {
                Content = d[5..],
                Tag = d,
                FontSize = 11.5,
                Padding = new Thickness(10, 4, 10, 4),
                CornerRadius = new CornerRadius(14),
                Background = new SolidColorBrush(isSel ? Color(0xFF0B6B8A) : Microsoft.UI.Colors.White),
                Foreground = new SolidColorBrush(isSel ? Microsoft.UI.Colors.White : Color(0xFF57544D)),
                BorderThickness = new Thickness(1),
                BorderBrush = new SolidColorBrush(Color(0xFFE4E2DC)),
            };
            b.Click += (_, _) => { _selDate = d; Rebuild(); };
            sp.Children.Add(b);
        }
        return new ScrollViewer { Content = sp, HorizontalScrollMode = Microsoft.UI.Xaml.Controls.ScrollScrollMode.Auto,
            HorizontalScrollBarVisibility = Microsoft.UI.Xaml.Controls.ScrollBarVisibility.Auto, VerticalScrollBarVisibility = Microsoft.UI.Xaml.Controls.ScrollBarVisibility.Disabled, Margin = new Thickness(0, 2, 0, 0) };
    }

    // ── 迷你日历 ──
    UIElement BuildCalendar()
    {
        var sel = DateTime.Parse(_selDate);
        var first = new DateTime(sel.Year, sel.Month, 1);
        int lead = ((int)first.DayOfWeek + 6) % 7; // 周一为首
        int days = DateTime.DaysInMonth(sel.Year, sel.Month);
        var entryDates = _trip.Days.Where(d => d.Items.Count > 0).Select(d => d.Date).ToHashSet();

        var card = Border_Card();
        var sp = new StackPanel { Spacing = 6 };
        sp.Children.Add(new TextBlock { Text = $"{sel.Year} 年 {sel.Month} 月", FontSize = 12, Foreground = ColorBrush(0xFF57544D) });
        var grid = new Grid();
        for (int c = 0; c < 7; c++) grid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        string[] heads = { "一", "二", "三", "四", "五", "六", "日" };
        var headRow = new Grid { ColumnSpacing = 2 };
        for (int c = 0; c < 7; c++)
        {
            headRow.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            var t = new TextBlock { Text = heads[c], FontSize = 9.5, Foreground = ColorBrush(0xFF8A867C),
                HorizontalAlignment = HorizontalAlignment.Center };
            Grid.SetColumn(t, c);
            headRow.Children.Add(t);
        }
        sp.Children.Add(headRow);
        for (int r = 0; r < (lead + days + 6) / 7; r++)
        {
            var row = new Grid { ColumnSpacing = 2 };
            for (int c = 0; c < 7; c++) row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            for (int c = 0; c < 7; c++)
            {
                int num = r * 7 + c + 1 - lead;
                var cell = new Border { CornerRadius = new CornerRadius(6), Padding = new Thickness(0, 4, 0, 4) };
                if (num >= 1 && num <= days)
                {
                    var ds = $"{sel.Year:0000}-{sel.Month:00}-{num:00}";
                    var t = new TextBlock { Text = num.ToString(), FontSize = 10.5, HorizontalAlignment = HorizontalAlignment.Center };
                    if (ds == _selDate) { cell.BorderBrush = ColorBrush(0xFF0B6B8A); cell.BorderThickness = new Thickness(1.4); t.Foreground = ColorBrush(0xFF0B6B8A); t.FontWeight = Microsoft.UI.Text.FontWeights.SemiBold; }
                    else if (entryDates.Contains(ds)) { cell.Background = ColorBrush(0xFFE1EFF4); t.Foreground = ColorBrush(0xFF0B6B8A); t.FontWeight = Microsoft.UI.Text.FontWeights.Medium; }
                    cell.Child = t;
                    var d2 = ds;
                    cell.PointerPressed += (_, _) => { _selDate = d2; Rebuild(); };
                }
                Grid.SetColumn(cell, c);
                row.Children.Add(cell);
            }
            sp.Children.Add(row);
        }
        card.Child = sp;
        return card;
    }

    UIElement BuildDayHeader()
    {
        var items = _trip.Days.FirstOrDefault(d => d.Date == _selDate)?.Items ?? new List<TripItem>();
        var sum = items.Sum(i => i.Cost);
        var card = Border_Card();
        var sp = new StackPanel();
        sp.Children.Add(new TextBlock { Text = $"{_selDate} · {items.Count} 条目 · 合计 ¥{sum}", FontSize = 10.5, Foreground = ColorBrush(0xFF8A867C) });
        card.Child = sp;
        return card;
    }

    // ── 当天条目 ──
    UIElement BuildEntries()
    {
        var panel = new StackPanel { Spacing = 8 };
        var items = _trip.Days.FirstOrDefault(d => d.Date == _selDate)?.Items
                    ?? new List<TripItem>();
        foreach (var it in items) panel.Children.Add(BuildEntryCard(it));
        return panel;
    }

    UIElement BuildEntryCard(TripItem it)
    {
        var card = Border_Card();
        var sp = new StackPanel { Spacing = 5 };

        var head = new Grid { ColumnDefinitions = { new ColumnDefinition { Width = new GridLength(38) },
            new ColumnDefinition { Width = new GridLength(30) }, new ColumnDefinition(), new ColumnDefinition { Width = new GridLength(1, GridUnitType.Auto) } } };
        head.Children.Add(new TextBlock { Text = it.TimeStart, FontSize = 11, Foreground = ColorBrush(0xFF8A867C), VerticalAlignment = VerticalAlignment.Center });
        var kindBox = new Border { Background = ColorBrush(0xFFF1F0EC), CornerRadius = new CornerRadius(7), Width = 26, Height = 26 };
        kindBox.Child = new FontIcon { Glyph = KindGlyph(it.Kind), FontSize = 12, Foreground = ColorBrush(0xFF57544D) };
        Grid.SetColumn(kindBox, 1);
        head.Children.Add(kindBox);
        var w = new TextBlock { Text = it.Place, FontSize = 12.8, VerticalAlignment = VerticalAlignment.Center, TextWrapping = TextWrapping.Wrap };
        Grid.SetColumn(w, 2);
        head.Children.Add(w);
        var right = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 4, VerticalAlignment = VerticalAlignment.Center };
        if (it.Cost > 0) right.Children.Add(new TextBlock { Text = $"¥{it.Cost}", FontSize = 12, Foreground = ColorBrush(0xFFA63D2A), FontWeight = Microsoft.UI.Text.FontWeights.SemiBold, Margin = new Thickness(0, 0, 4, 0) });
        var more = new Button { Content = new FontIcon { Glyph = "\uE712", FontSize = 13 }, Background = new SolidColorBrush(Microsoft.UI.Colors.Transparent), BorderThickness = new Thickness(0), Padding = new Thickness(2) };
        var menu = new MenuFlyout();
        var miEdit = new MenuFlyoutItem { Text = Localization.L.T("common.edit") };
        miEdit.Click += (_, _) => EditItem(it);
        var miDel = new MenuFlyoutItem { Text = Localization.L.T("common.delete") };
        miDel.Click += (_, _) => { _trip.RemoveItem(it.Id); Persist(); };
        menu.Items.Add(miEdit); menu.Items.Add(miDel);
        more.Flyout = menu;
        right.Children.Add(more);
        Grid.SetColumn(right, 3);
        head.Children.Add(right);
        sp.Children.Add(head);

        if (it.TimeEnd != null || it.TransportMode != null)
        {
            var sub = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8, Margin = new Thickness(38, 0, 0, 0) };
            if (it.TimeEnd != null) sub.Children.Add(new TextBlock { Text = $"{it.TimeStart}–{it.TimeEnd}", FontSize = 10.5, Foreground = ColorBrush(0xFF8A867C) });
            if (it.TransportMode != null) sub.Children.Add(new TextBlock { Text = ModeName(it.TransportMode), FontSize = 10.5, Foreground = ColorBrush(0xFF8A867C) });
            sp.Children.Add(sub);
        }

        foreach (var nb in it.NoteBlocks)
        {
            if (nb.Type == "text" && !string.IsNullOrWhiteSpace(nb.Content))
                sp.Children.Add(new TextBlock { Text = nb.Content, FontSize = 12, Foreground = ColorBrush(0xFF57544D),
                    TextWrapping = TextWrapping.Wrap, Margin = new Thickness(38, 2, 4, 0) });
            else if (nb.Type == "image" && nb.Media != null)
            {
                var path = Path.Combine(TripStore.MediaDir(_trip.Id), nb.Media);
                if (File.Exists(path))
                {
                    var img = new Image { Height = 110, Margin = new Thickness(38, 4, 0, 0), HorizontalAlignment = HorizontalAlignment.Left };
                    img.Source = new BitmapImage(new Uri(path));
                    sp.Children.Add(img);
                }
            }
        }
        if (it.Coord != null)
        {
            var btn = new Button
            {
                Content = $"导航 {it.Coord.Lat:0.####}, {it.Coord.Lng:0.####}",
                FontSize = 11, Padding = new Thickness(9, 4, 9, 4), Margin = new Thickness(38, 6, 0, 0),
                CornerRadius = new CornerRadius(8),
                Background = ColorBrush(0xFFE1EFF4), Foreground = ColorBrush(0xFF0B6B8A), BorderThickness = new Thickness(0),
            };
            var lng = it.Coord.Lng; var lat = it.Coord.Lat;
            btn.Click += (_, _) => _ = Launcher.LaunchUriAsync(new Uri($"https://uri.amap.com/marker?position={lng},{lat}&coordinate=wgs84&callnative=1"));
            sp.Children.Add(btn);
        }
        card.Child = sp;
        return card;
    }

    // ── 动作 ──
    void OnBack(object sender, RoutedEventArgs e) => Frame.GoBack();

    void OnAddEntry(object sender, RoutedEventArgs e) => EditItem(null);

    void EditItem(TripItem? existing)
    {
        var dlg = new EntryDialog(_trip.Id, _selDate, existing) { XamlRoot = App.MWindow!.Content.XamlRoot! };
        _ = dlg.ShowAsync();
        dlg.Closed += (_, _) =>
        {
            if (dlg.Result == null) return;
            _trip.UpsertItem(dlg.ResultDate, dlg.Result);
            Persist();
        };
    }

    async void OnExport(object sender, RoutedEventArgs e)
    {
        var picker = new Windows.Storage.Pickers.FileSavePicker();
        WinRT.Interop.InitializeWithWindow.Initialize(picker, WinRT.Interop.WindowNative.GetWindowHandle(App.MWindow));
        picker.SuggestedFileName = _trip.Title;
        picker.FileTypeChoices.Add("TripBook", new List<string> { ".tripbook.json" });
        var file = await picker.PickSaveFileAsync();
        if (file == null) return;
        await Windows.Storage.FileIO.WriteTextAsync(file, TripStore.Export(_trip));
    }

    void Persist()
    {
        TripStore.Save(_trip);
        Rebuild();
    }

    // ── 小工具 ──
    static Border Border_Card() => new()
    {
        Background = new SolidColorBrush(Microsoft.UI.Colors.White),
        CornerRadius = new CornerRadius(10),
        Padding = new Thickness(14),
        BorderBrush = new SolidColorBrush(Color(0xFFE4E2DC)),
        BorderThickness = new Thickness(1),
    };

    static Windows.UI.Color Color(int rgb) =>
        Microsoft.UI.ColorHelper.FromArgb(255, (byte)(rgb >> 16), (byte)(rgb >> 8 & 0xFF), (byte)(rgb & 0xFF));

    static SolidColorBrush ColorBrush(int rgb) => new(Color(rgb));

    static string KindGlyph(EntryKind k) => k switch
    {
        EntryKind.Transport => "\uE839",  // bus
        EntryKind.Activity => "\uE7B3",   // landmark
        EntryKind.Meal => "\uE7D8",       // eat drink
        _ => "\uE8A5",                    // box
    };

    static string KindName(EntryKind k) => Localization.L.T("entry.kind." + k.ToString().ToLowerInvariant());

    static string ModeName(string m) => m switch
    {
        "bus" => "公交 / 班车", "taxi" => "打车", "train" => "火车", "flight" => "飞机", "walk" => "步行", _ => m,
    };
}
