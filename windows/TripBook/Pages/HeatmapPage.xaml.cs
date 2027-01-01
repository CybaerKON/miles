using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;
using TripBook.Data;
using TripBook.Models;
using TripBook.Util;

namespace TripBook.Pages;

/// D3：热力图 = 统计 Tab。四指标（消费/足迹/强度/记录）× 范围（全部/本周/本月/今年）+ 指定行程本（二级选择页带搜索）。
public sealed partial class HeatmapPage : Page
{
    List<Trip> _trips = new();
    string? _tripId;
    DateTime _ym = new(DateTime.Today.Year, DateTime.Today.Month, 1);
    bool _ready;

    public HeatmapPage()
    {
        InitializeComponent();
        Loaded += (_, _) => Reload();
    }

    void Reload()
    {
        _ready = false;
        var L = Localization.L.T;
        TxTitle.Text = L("heat.title");
        TxPlanLabel.Text = L("heat.filter.plan");
        var labels = new[] { L("heat.metric.cost"), L("heat.metric.footprint"), L("heat.metric.intensity"), L("heat.metric.records") };
        for (var i = 0; i < Metric.Items.Count && i < labels.Length; i++)
            if (Metric.Items[i] is RadioButton rb) rb.Content = labels[i];
        var ranges = new[] { L("heat.range.all"), L("heat.range.week"), L("heat.range.month"), L("heat.range.year") };
        for (var i = 0; i < Range.Items.Count && i < ranges.Length; i++)
            if (Range.Items[i] is RadioButton rb) rb.Content = ranges[i];
        _trips = TripStore.LoadAll();
        _ready = true;
        Render();
    }

    void OnChanged(object sender, SelectionChangedEventArgs e)
    {
        if (!_ready) return;
        Render();
    }

    void Render()
    {
        if (!_ready) return;
        var L = Localization.L.T;
        var sel = _trips.FirstOrDefault(t => t.Id == _tripId);
        TxPlanValue.Text = sel?.Title ?? L("heat.plan.all");
        RangePanel.Visibility = _tripId == null ? Visibility.Visible : Visibility.Collapsed;

        var metric = Math.Max(0, Metric.SelectedIndex);
        var rangeIdx = Math.Max(0, Range.SelectedIndex);
        var today = DateTime.Today;
        DateTime? from = rangeIdx switch
        {
            1 => today.AddDays(-(((int)today.DayOfWeek + 6) % 7)),
            2 => new DateTime(today.Year, today.Month, 1),
            3 => new DateTime(today.Year, 1, 1),
            _ => null,
        };

        var items = new List<(string Date, TripItem Item)>();
        foreach (var t in _trips)
        {
            if (_tripId != null && t.Id != _tripId) continue;
            foreach (var d in t.Days)
                foreach (var it in d.Items)
                {
                    if (_tripId == null && from != null && string.CompareOrdinal(d.Date, from.Value.ToString("yyyy-MM-dd")) < 0) continue;
                    items.Add((d.Date, it));
                }
        }

        ContentPanel.Children.Clear();
        if (items.Count == 0)
        {
            ContentPanel.Children.Add(new TextBlock { Text = L("heat.empty"), Foreground = ColorBrush(0xFF8A867C), Margin = new Thickness(0, 20, 0, 20) });
            return;
        }
        switch (metric)
        {
            case 0: RenderCost(items); break;
            case 1: RenderFootprint(items); break;
            case 2: RenderIntensity(items); break;
            default: RenderRecords(items); break;
        }
    }

    // 消费：按地点（前 10）
    void RenderCost(List<(string Date, TripItem Item)> items)
    {
        var L = Localization.L.T;
        var byPlace = items.GroupBy(x => x.Item.Place).Select(g => (Place: g.Key, Sum: g.Sum(x => x.Item.Cost)))
            .Where(x => x.Sum > 0).OrderByDescending(x => x.Sum).Take(10).ToList();
        var max = byPlace.Count > 0 ? byPlace.Max(x => x.Sum) : 1;
        var sp = new StackPanel { Spacing = 0 };
        sp.Children.Add(new TextBlock { Text = L("heat.cost.byPlace"), FontSize = 12, Foreground = ColorBrush(0xFF8A867C), Margin = new Thickness(0, 0, 0, 6) });
        foreach (var (place, sum) in byPlace)
        {
            var row = new Grid { ColumnSpacing = 8, Margin = new Thickness(0, 4, 0, 4) };
            row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Auto) });
            row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(90) });
            row.Children.Add(new TextBlock { Text = place, FontSize = 12.5, TextTrimming = TextTrimming.CharacterEllipsis, VerticalAlignment = VerticalAlignment.Center });
            var val = new TextBlock { Text = $"¥{Fmt.Money(sum)}", FontSize = 12, Foreground = ColorBrush(0xFFA63D2A), VerticalAlignment = VerticalAlignment.Center };
            Grid.SetColumn(val, 1);
            row.Children.Add(val);
            var bar = new Grid { Width = 90, Height = 8, VerticalAlignment = VerticalAlignment.Center };
            bar.Children.Add(new Border { Background = ColorBrush(0xFFF1F0EC), CornerRadius = new CornerRadius(4) });
            bar.Children.Add(new Border
            {
                Background = ColorBrush(0xFFA63D2A), CornerRadius = new CornerRadius(4),
                HorizontalAlignment = HorizontalAlignment.Left,
                Width = Math.Max(2, 90 * (sum / max)),
            });
            Grid.SetColumn(bar, 2);
            row.Children.Add(bar);
            sp.Children.Add(row);
        }
        ContentPanel.Children.Add(Card(sp));
    }

    // 足迹：地点次数
    void RenderFootprint(List<(string Date, TripItem Item)> items)
    {
        var L = Localization.L.T;
        var byPlace = items.GroupBy(x => x.Item.Place).Select(g => (Place: g.Key, N: g.Count())).OrderByDescending(x => x.N).Take(20).ToList();
        var sp = new StackPanel { Spacing = 0 };
        sp.Children.Add(new TextBlock { Text = L("heat.footprint.count").Replace("{n}", byPlace.Count.ToString()), FontSize = 12, Foreground = ColorBrush(0xFF8A867C), Margin = new Thickness(0, 0, 0, 6) });
        foreach (var (place, n) in byPlace)
        {
            var row = new Grid { Margin = new Thickness(0, 4, 0, 4) };
            row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Auto) });
            row.Children.Add(new TextBlock { Text = place, FontSize = 12.5, TextTrimming = TextTrimming.CharacterEllipsis });
            var val = new TextBlock { Text = L("heat.footprint.visits").Replace("{n}", n.ToString()), FontSize = 12, Foreground = ColorBrush(0xFF0B6B8A) };
            Grid.SetColumn(val, 1);
            row.Children.Add(val);
            sp.Children.Add(row);
        }
        ContentPanel.Children.Add(Card(sp));
    }

    // 强度：月历 + 最忙几天
    void RenderIntensity(List<(string Date, TripItem Item)> items)
    {
        var L = Localization.L.T;
        var byDay = items.GroupBy(x => x.Date).ToDictionary(g => g.Key, g => g.Count());
        var sumByDay = items.GroupBy(x => x.Date).ToDictionary(g => g.Key, g => g.Sum(x => x.Item.Cost));
        var max = byDay.Values.DefaultIfEmpty(1).Max();

        var head = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8, Margin = new Thickness(0, 0, 0, 8) };
        var prev = new Button { Content = new FontIcon { Glyph = "\uE76B", FontSize = 12 }, Padding = new Thickness(8, 4, 8, 4) };
        prev.Click += (_, _) => { _ym = _ym.AddMonths(-1); Render(); };
        var next = new Button { Content = new FontIcon { Glyph = "\uE76C", FontSize = 12 }, Padding = new Thickness(8, 4, 8, 4) };
        next.Click += (_, _) => { _ym = _ym.AddMonths(1); Render(); };
        head.Children.Add(prev);
        head.Children.Add(new TextBlock { Text = $"{_ym.Year} · {_ym.Month}", FontSize = 12.5, VerticalAlignment = VerticalAlignment.Center, Foreground = ColorBrush(0xFF57544D) });
        head.Children.Add(next);
        head.Children.Add(new TextBlock { Text = L("heat.intensity.byDay"), FontSize = 12, Foreground = ColorBrush(0xFF8A867C), VerticalAlignment = VerticalAlignment.Center, Margin = new Thickness(10, 0, 0, 0) });

        var grid = new Grid { RowSpacing = 3, ColumnSpacing = 3 };
        for (var c = 0; c < 7; c++) grid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        string[] heads = { "一", "二", "三", "四", "五", "六", "日" };
        for (var c = 0; c < 7; c++)
        {
            var h = new TextBlock { Text = heads[c], FontSize = 10, Foreground = ColorBrush(0xFF8A867C), HorizontalAlignment = HorizontalAlignment.Center };
            Grid.SetColumn(h, c);
            grid.Children.Add(h);
        }
        var lead = (((int)new DateTime(_ym.Year, _ym.Month, 1).DayOfWeek) + 6) % 7;
        var dim = DateTime.DaysInMonth(_ym.Year, _ym.Month);
        var rows = (lead + dim + 6) / 7;
        for (var r = 0; r < rows; r++) grid.RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });
        for (var r = 0; r < rows; r++)
        {
            for (var c = 0; c < 7; c++)
            {
                var num = r * 7 + c - lead + 1;
                var cell = new Border { Height = 32, CornerRadius = new CornerRadius(6), Background = ColorBrush(0xFFF1F0EC) };
                if (num >= 1 && num <= dim)
                {
                    var ds = $"{_ym.Year:0000}-{_ym.Month:00}-{num:00}";
                    var cnt = byDay.GetValueOrDefault(ds);
                    if (cnt > 0)
                    {
                        var alpha = (byte)Math.Clamp((int)(255 * (0.18 + 0.72 * cnt / (double)max)), 0, 255);
                        cell.Background = new SolidColorBrush(Windows.UI.Color.FromArgb(alpha, 0x0B, 0x6B, 0x8A));
                    }
                    cell.Child = new TextBlock
                    {
                        Text = num.ToString(), FontSize = 10.5,
                        HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center,
                        Foreground = cnt > 0 && cnt / (double)max > 0.45 ? new SolidColorBrush(Microsoft.UI.Colors.White) : ColorBrush(0xFF57544D),
                    };
                }
                Grid.SetRow(cell, r + 1);
                Grid.SetColumn(cell, c);
                grid.Children.Add(cell);
            }
        }

        var sp = new StackPanel { Spacing = 0 };
        sp.Children.Add(head);
        sp.Children.Add(grid);
        ContentPanel.Children.Add(Card(sp));

        var top = new StackPanel { Spacing = 0 };
        top.Children.Add(new TextBlock { Text = L("heat.intensity.top"), FontSize = 12, Foreground = ColorBrush(0xFF8A867C), Margin = new Thickness(0, 0, 0, 6) });
        foreach (var (date, n) in byDay.OrderByDescending(kv => kv.Value).Take(5))
        {
            var row = new Grid { Margin = new Thickness(0, 4, 0, 4) };
            row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Auto) });
            row.Children.Add(new TextBlock { Text = date, FontSize = 12.5 });
            var val = new TextBlock { Text = $"{n} · ¥{Fmt.Money(sumByDay.GetValueOrDefault(date))}", FontSize = 12, Foreground = ColorBrush(0xFF57544D) };
            Grid.SetColumn(val, 1);
            row.Children.Add(val);
            top.Children.Add(row);
        }
        ContentPanel.Children.Add(Card(top));
    }

    // 记录：图片数 + 备注字数密度
    void RenderRecords(List<(string Date, TripItem Item)> items)
    {
        var L = Localization.L.T;
        var scores = items.GroupBy(x => x.Item.Place).Select(g => (Place: g.Key, Score: g.Sum(x =>
        {
            var text = string.Join("", x.Item.NoteBlocks.Where(b => b.Type == "text").Select(b => b.Content ?? "")).Length;
            var media = x.Item.NoteBlocks.Count(b => b.Type != "text" && !string.IsNullOrEmpty(b.Media));
            return text / 8 + media * 12;
        }))).Where(x => x.Score > 0).OrderByDescending(x => x.Score).Take(10).ToList();

        var sp = new StackPanel { Spacing = 0 };
        sp.Children.Add(new TextBlock { Text = L("heat.records.byPlace"), FontSize = 12, Foreground = ColorBrush(0xFF8A867C), Margin = new Thickness(0, 0, 0, 6) });
        if (scores.Count == 0)
        {
            sp.Children.Add(new TextBlock { Text = L("heat.empty"), FontSize = 12.5, Foreground = ColorBrush(0xFF8A867C) });
        }
        else
        {
            foreach (var (place, score) in scores)
            {
                var row = new Grid { Margin = new Thickness(0, 4, 0, 4) };
                row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
                row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Auto) });
                row.Children.Add(new TextBlock { Text = place, FontSize = 12.5, TextTrimming = TextTrimming.CharacterEllipsis });
                var val = new TextBlock { Text = L("heat.records.score").Replace("{n}", score.ToString()), FontSize = 12, Foreground = ColorBrush(0xFF0B6B8A) };
                Grid.SetColumn(val, 1);
                row.Children.Add(val);
                sp.Children.Add(row);
            }
        }
        ContentPanel.Children.Add(Card(sp));
    }

    // ── 行程本二级选择页（顶部搜索：计划名或该计划下的条目名）──
    async void OnPickPlan(object sender, RoutedEventArgs e)
    {
        var L = Localization.L.T;
        var search = new TextBox { PlaceholderText = L("heat.plan.searchHint") };
        var listPanel = new StackPanel { Spacing = 2 };
        var countText = new TextBlock { FontSize = 11, Foreground = ColorBrush(0xFF8A867C), Margin = new Thickness(2, 4, 0, 4) };
        var body = new StackPanel { Width = 480, Spacing = 6 };
        body.Children.Add(search);
        body.Children.Add(countText);
        body.Children.Add(new ScrollViewer
        {
            MaxHeight = 420,
            Content = listPanel,
            VerticalScrollBarVisibility = ScrollBarVisibility.Auto,
        });
        var dialog = new ContentDialog
        {
            XamlRoot = Content.XamlRoot,
            Title = L("heat.plan.finding"),
            Content = body,
            CloseButtonText = L("common.close"),
        };
        dialog.Resources["ContentDialogMaxWidth"] = 560d;

        void Fill()
        {
            listPanel.Children.Clear();
            var q = search.Text.Trim();
            if (q.Length == 0)
            {
                countText.Text = L("heat.plan.count").Replace("{n}", _trips.Count.ToString());
                listPanel.Children.Add(PickRow(L("heat.plan.all"), L("heat.plan.count").Replace("{n}", _trips.Count.ToString()), _tripId == null, () =>
                {
                    _tripId = null;
                    dialog.Hide();
                    Render();
                }));
            }
            else
            {
                countText.Text = "";
            }
            foreach (var t in _trips)
            {
                var places = t.Days.SelectMany(d => d.Items).Select(i => i.Place).Where(p => !string.IsNullOrWhiteSpace(p)).Distinct().ToList();
                var titleMatch = q.Length == 0 || t.Title.Contains(q, StringComparison.OrdinalIgnoreCase);
                var matched = q.Length == 0 ? new List<string>() : places.Where(p => p.Contains(q, StringComparison.OrdinalIgnoreCase)).ToList();
                if (!titleMatch && matched.Count == 0) continue;
                var sub = matched.Count > 0
                    ? L("heat.plan.matchItem").Replace("{items}", string.Join("、", matched.Take(4)))
                    : $"{t.DateStart} – {t.DateEnd} · {t.Days.Count} {L("plan.days")} · {t.ItemCount}";
                var tid = t.Id;
                listPanel.Children.Add(PickRow(t.Title, sub, _tripId == tid, () =>
                {
                    _tripId = tid;
                    dialog.Hide();
                    Render();
                }));
            }
            if (listPanel.Children.Count == 0)
                listPanel.Children.Add(new TextBlock
                {
                    Text = L("heat.plan.noMatch"), Foreground = ColorBrush(0xFF8A867C), FontSize = 12.5,
                    Margin = new Thickness(0, 24, 0, 24), HorizontalAlignment = HorizontalAlignment.Center,
                });
        }

        search.TextChanged += (_, _) => Fill();
        Fill();
        _ = dialog.ShowAsync();
    }

    Button PickRow(string title, string sub, bool selected, Action onClick)
    {
        var grid = new Grid();
        grid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        grid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Auto) });
        var sp = new StackPanel();
        sp.Children.Add(new TextBlock
        {
            Text = title, FontSize = 13.5,
            FontWeight = selected ? Microsoft.UI.Text.FontWeights.SemiBold : Microsoft.UI.Text.FontWeights.Normal,
            Foreground = selected ? ColorBrush(0xFF0B6B8A) : ColorBrush(0xFF1C1B18),
            TextTrimming = TextTrimming.CharacterEllipsis,
        });
        sp.Children.Add(new TextBlock { Text = sub, FontSize = 11, Foreground = ColorBrush(0xFF8A867C), TextWrapping = TextWrapping.Wrap, MaxLines = 2 });
        grid.Children.Add(sp);
        if (selected)
        {
            var check = new FontIcon { Glyph = "\uE73E", FontSize = 13, Foreground = ColorBrush(0xFF0B6B8A) };
            Grid.SetColumn(check, 1);
            grid.Children.Add(check);
        }
        var b = new Button
        {
            Content = grid,
            HorizontalAlignment = HorizontalAlignment.Stretch,
            HorizontalContentAlignment = HorizontalAlignment.Stretch,
            Background = new SolidColorBrush(Microsoft.UI.Colors.Transparent),
            BorderThickness = new Thickness(0),
            Padding = new Thickness(6, 8, 6, 8),
        };
        b.Click += (_, _) => onClick();
        return b;
    }

    static Border Card(UIElement child) => new()
    {
        Background = new SolidColorBrush(Microsoft.UI.Colors.White),
        CornerRadius = new CornerRadius(12),
        Padding = new Thickness(14),
        BorderBrush = new SolidColorBrush(Color(0xFFE4E2DC)),
        BorderThickness = new Thickness(1),
        Child = child,
    };

    static Windows.UI.Color Color(uint rgb) => new()
    { A = 255, R = (byte)(rgb >> 16), G = (byte)((rgb >> 8) & 0xFF), B = (byte)(rgb & 0xFF) };

    static SolidColorBrush ColorBrush(uint rgb) => new(Color(rgb));
}
