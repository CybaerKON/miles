using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Input;
using Microsoft.UI.Xaml.Media;
using Microsoft.UI.Xaml.Media.Imaging;
using Windows.System;
using TripBook.Data;
using TripBook.Util;
using TripBook.Models;
using Windows.Storage.Pickers;

namespace TripBook.Pages;

/// 详情页：概览（预算分类加和）+ 逐日条 + 迷你日历 + 当天条目卡（时间列/大标题/折叠备注/图片横排+N/点开详情）。
public sealed partial class TripDetailPage : Page
{
    Trip _trip = null!;
    string _selDate = "";

    public TripDetailPage()
    {
        InitializeComponent();
        TxExport.Text = Localization.L.T("data.exportOne");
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
        var sums = new Dictionary<EntryKind, double>();
        foreach (var (_, it) in _trip.SortedItems())
            sums[it.Kind] = sums.GetValueOrDefault(it.Kind) + it.Cost;

        var card = Border_Card();
        var sp = new StackPanel { Spacing = 4 };
        sp.Children.Add(new TextBlock { Text = Localization.L.T("overview.title"), FontSize = 12, Foreground = ColorBrush(0xFF8A867C) });

        foreach (var (kind, glyph) in new[] {
            (EntryKind.Transport, "\uE839"), (EntryKind.Activity, "\uE7B3"),
            (EntryKind.Meal, "\uE7D8"), (EntryKind.Other, "\uE8A5") })
        {
            var grid = new Grid();
            grid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            grid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Auto) });
            var row = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 10, Padding = new Thickness(0, 3, 0, 3) };
            row.Children.Add(new FontIcon { Glyph = glyph, FontSize = 13, Foreground = ColorBrush(0xFF57544D) });
            row.Children.Add(new TextBlock { Text = KindName(kind), Foreground = ColorBrush(0xFF57544D), FontSize = 12.5, VerticalAlignment = VerticalAlignment.Center });
            grid.Children.Add(row);
            var amount = new TextBlock { Text = $"¥{Fmt.Money(sums.GetValueOrDefault(kind))}", FontSize = 12.5 };
            Grid.SetColumn(amount, 1);
            grid.Children.Add(amount);
            sp.Children.Add(grid);
        }
        sp.Children.Add(new Border { Height = 1, Background = ColorBrush(0xFFE4E2DC), Margin = new Thickness(0, 6, 0, 6) });
        var total = new Grid();
        total.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        total.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Auto) });
        total.Children.Add(new TextBlock { Text = Localization.L.T("overview.total"), FontWeight = Microsoft.UI.Text.FontWeights.SemiBold, FontSize = 13.5 });
        var tb = new TextBlock { Text = $"¥{Fmt.Money(_trip.TotalCost)}", FontSize = 17, FontWeight = Microsoft.UI.Text.FontWeights.SemiBold, Foreground = ColorBrush(0xFFA63D2A) };
        Grid.SetColumn(tb, 1);
        total.Children.Add(tb);
        sp.Children.Add(total);
        sp.Children.Add(new TextBlock
        {
            Text = $"{_trip.Days.Count} {Localization.L.T("plan.days")} · {_trip.ItemCount} · {_trip.PhotoCount}",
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
                Content = d.Length >= 10 ? d[5..] : d,
                Tag = d,
                FontSize = 12,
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
        return new ScrollViewer
        {
            Content = sp,
            HorizontalScrollMode = ScrollMode.Auto,
            HorizontalScrollBarVisibility = ScrollBarVisibility.Auto,
            VerticalScrollBarVisibility = ScrollBarVisibility.Disabled,
            Margin = new Thickness(0, 2, 0, 0),
        };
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
        string[] heads = { "一", "二", "三", "四", "五", "六", "日" };
        var headRow = new Grid { ColumnSpacing = 2 };
        for (int c = 0; c < 7; c++)
        {
            headRow.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            var t = new TextBlock { Text = heads[c], FontSize = 9.5, Foreground = ColorBrush(0xFF8A867C), HorizontalAlignment = HorizontalAlignment.Center };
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
                    cell.Tapped += (_, _) => { _selDate = d2; Rebuild(); };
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
        card.Padding = new Thickness(12, 8, 12, 8);
        var sp = new StackPanel();
        sp.Children.Add(new TextBlock { Text = $"{_selDate} · {items.Count} · ¥{Fmt.Money(sum)}", FontSize = 11, Foreground = ColorBrush(0xFF8A867C) });
        card.Child = sp;
        return card;
    }

    // ── 当天条目 ──
    UIElement BuildEntries()
    {
        var panel = new StackPanel { Spacing = 8 };
        var items = _trip.Days.FirstOrDefault(d => d.Date == _selDate)?.Items ?? new List<TripItem>();
        if (items.Count == 0)
        {
            panel.Children.Add(new TextBlock
            {
                Text = Localization.L.T("day.empty"),
                Foreground = ColorBrush(0xFF8A867C),
                Margin = new Thickness(0, 18, 0, 18),
                HorizontalAlignment = HorizontalAlignment.Center,
            });
            return panel;
        }
        foreach (var it in items) panel.Children.Add(BuildEntryCard(it));
        return panel;
    }

    UIElement BuildEntryCard(TripItem it)
    {
        var media = it.NoteBlocks.Where(b => b.Type != "text" && !string.IsNullOrEmpty(b.Media)).Select(b => b.Media!).ToList();
        var textPreview = string.Join("\n", it.NoteBlocks.Where(b => b.Type == "text" && !string.IsNullOrWhiteSpace(b.Content)).Select(b => b.Content!.Trim()));

        var card = Border_Card();
        card.Padding = new Thickness(12, 10, 6, 10);
        card.Tapped += (_, _) => OpenDetail(it);

        var grid = new Grid();
        grid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(52) });
        grid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });

        // 左侧时间列
        var left = new StackPanel { Spacing = 1 };
        left.Children.Add(new TextBlock { Text = it.TimeStart, FontSize = 16, FontWeight = Microsoft.UI.Text.FontWeights.Bold, Foreground = ColorBrush(0xFF0B6B8A) });
        if (!string.IsNullOrEmpty(it.TimeEnd))
            left.Children.Add(new TextBlock { Text = it.TimeEnd, FontSize = 11.5, Foreground = ColorBrush(0xFF57544D) });
        var kindBox = new Border
        {
            Background = ColorBrush(0xFFF1F0EC), CornerRadius = new CornerRadius(7), Width = 24, Height = 24,
            Margin = new Thickness(0, 5, 0, 0), HorizontalAlignment = HorizontalAlignment.Left,
        };
        kindBox.Child = new FontIcon { Glyph = KindGlyph(it.Kind), FontSize = 12, Foreground = ColorBrush(0xFF57544D) };
        left.Children.Add(kindBox);
        grid.Children.Add(left);

        var content = new StackPanel { Spacing = 4, Margin = new Thickness(8, 0, 6, 0) };
        Grid.SetColumn(content, 1);

        // 标题行 + 三点菜单
        var titleRow = new Grid();
        titleRow.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        titleRow.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Auto) });
        titleRow.Children.Add(new TextBlock
        {
            Text = it.Place, FontSize = 16.5, FontWeight = Microsoft.UI.Text.FontWeights.SemiBold,
            TextWrapping = TextWrapping.Wrap, VerticalAlignment = VerticalAlignment.Center,
        });
        var more = new Button
        {
            Content = new FontIcon { Glyph = "\uE712", FontSize = 13 },
            Background = new SolidColorBrush(Microsoft.UI.Colors.Transparent),
            BorderThickness = new Thickness(0), Padding = new Thickness(6, 2, 6, 2),
            VerticalAlignment = VerticalAlignment.Top,
        };
        var menu = new MenuFlyout();
        var miEdit = new MenuFlyoutItem { Text = Localization.L.T("common.edit") };
        miEdit.Click += (_, _) => EditItem(it);
        var miDel = new MenuFlyoutItem { Text = Localization.L.T("common.delete") };
        miDel.Click += (_, _) => { _trip.RemoveItem(it.Id); Persist(); };
        menu.Items.Add(miEdit);
        menu.Items.Add(miDel);
        more.Flyout = menu;
        Grid.SetColumn(more, 1);
        titleRow.Children.Add(more);
        content.Children.Add(titleRow);

        // 副信息
        var meta = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8 };
        if (it.Kind == EntryKind.Transport && !string.IsNullOrEmpty(it.TransportMode))
            meta.Children.Add(new TextBlock { Text = ModeName(it.TransportMode), FontSize = 11, Foreground = ColorBrush(0xFF8A867C), VerticalAlignment = VerticalAlignment.Center });
        if (it.Cost > 0)
            meta.Children.Add(new TextBlock { Text = $"¥{Fmt.Money(it.Cost)}", FontSize = 13.5, Foreground = ColorBrush(0xFFA63D2A), FontWeight = Microsoft.UI.Text.FontWeights.SemiBold });
        if (meta.Children.Count > 0) content.Children.Add(meta);

        // 备注折叠 2 行
        if (textPreview.Length > 0)
            content.Children.Add(new TextBlock
            {
                Text = textPreview, FontSize = 12, Foreground = ColorBrush(0xFF57544D),
                TextWrapping = TextWrapping.Wrap, MaxLines = 2, TextTrimming = TextTrimming.CharacterEllipsis,
            });

        // 图片横排（≤3 张 + N）
        if (media.Count > 0)
        {
            var strip = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 6, Margin = new Thickness(0, 2, 0, 0) };
            for (var i = 0; i < Math.Min(3, media.Count); i++)
            {
                var idx = i;
                strip.Children.Add(BuildThumb(media[i], () => OpenViewer(media, idx)));
            }
            if (media.Count > 3)
            {
                var moreBtn = new Button
                {
                    Width = 64, Height = 64, CornerRadius = new CornerRadius(8), Padding = new Thickness(0),
                    Background = ColorBrush(0xFFF1F0EC), BorderThickness = new Thickness(0),
                    Content = new TextBlock
                    {
                        Text = Localization.L.T("entry.photosMore").Replace("{n}", (media.Count - 3).ToString()),
                        FontWeight = Microsoft.UI.Text.FontWeights.SemiBold, Foreground = ColorBrush(0xFF57544D),
                    },
                };
                moreBtn.Click += (_, _) => OpenViewer(media, 3);
                strip.Children.Add(moreBtn);
            }
            content.Children.Add(strip);
        }

        // 底部：导航 + 详情提示
        var bottom = new Grid { Margin = new Thickness(0, 2, 0, 0) };
        bottom.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        bottom.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Auto) });
        if (it.Coord != null)
        {
            var btn = new Button
            {
                Content = $"{Localization.L.T("entry.navigate")} {it.Coord.Lat:0.##}, {it.Coord.Lng:0.##}",
                FontSize = 11, Padding = new Thickness(8, 3, 8, 3), CornerRadius = new CornerRadius(8),
                Background = ColorBrush(0xFFE1EFF4), Foreground = ColorBrush(0xFF0B6B8A), BorderThickness = new Thickness(0),
                HorizontalAlignment = HorizontalAlignment.Left,
            };
            var lng = it.Coord.Lng;
            var lat = it.Coord.Lat;
            btn.Click += (_, _) => _ = Launcher.LaunchUriAsync(new Uri($"https://uri.amap.com/marker?position={lng},{lat}&coordinate=wgs84&callnative=1"));
            bottom.Children.Add(btn);
        }
        var hint = new TextBlock { Text = Localization.L.T("entry.tapDetail"), FontSize = 10.5, Foreground = ColorBrush(0xFF8A867C), VerticalAlignment = VerticalAlignment.Center };
        Grid.SetColumn(hint, 1);
        bottom.Children.Add(hint);
        content.Children.Add(bottom);

        grid.Children.Add(content);
        card.Child = grid;
        return card;
    }

    UIElement BuildThumb(string name, Action onTap)
    {
        var path = Path.Combine(TripStore.MediaDir(_trip.Id), name);
        var b = new Border
        {
            Width = 64, Height = 64, CornerRadius = new CornerRadius(8),
            Background = ColorBrush(0xFFF1F0EC),
        };
        if (IsVideo(name))
        {
            b.Background = ColorBrush(0xFF2A2926);
            b.Child = new FontIcon { Glyph = "\uE768", FontSize = 20, Foreground = new SolidColorBrush(Microsoft.UI.Colors.White) };
        }
        else if (File.Exists(path))
        {
            b.Child = new Image { Source = new BitmapImage(new Uri(path)), Stretch = Stretch.UniformToFill };
        }
        b.Tapped += (_, e) => { e.Handled = true; onTap(); };
        return b;
    }

    static bool IsVideo(string name)
    {
        var n = name.ToLowerInvariant();
        return n.EndsWith(".mp4") || n.EndsWith(".mov") || n.EndsWith(".m4v") || n.EndsWith(".webm");
    }

    // ── 条目详情面板 ──
    void OpenDetail(TripItem it)
    {
        var L = Localization.L.T;
        var dlg = new ContentDialog
        {
            XamlRoot = Content.XamlRoot,
            PrimaryButtonText = L("common.edit"),
            SecondaryButtonText = L("common.delete"),
            CloseButtonText = L("common.close"),
            DefaultButton = ContentDialogButton.Close,
            Content = BuildDetailContent(it),
        };
        dlg.Resources["ContentDialogMaxWidth"] = 620d;
        dlg.PrimaryButtonClick += (_, a) => { a.Cancel = true; dlg.Hide(); EditItem(it); };
        dlg.SecondaryButtonClick += async (_, a) =>
        {
            a.Cancel = true;
            var confirm = new ContentDialog
            {
                XamlRoot = Content.XamlRoot,
                Title = L("common.delete"),
                Content = L("entry.deleteConfirm"),
                PrimaryButtonText = L("common.delete"),
                CloseButtonText = L("common.cancel"),
            };
            if (await confirm.ShowAsync() == ContentDialogResult.Primary)
            {
                dlg.Hide();
                _trip.RemoveItem(it.Id);
                Persist();
            }
        };
        _ = dlg.ShowAsync();
    }

    UIElement BuildDetailContent(TripItem it)
    {
        var L = Localization.L.T;
        var media = it.NoteBlocks.Where(b => b.Type != "text" && !string.IsNullOrEmpty(b.Media)).Select(b => b.Media!).ToList();
        var sp = new StackPanel { Spacing = 10, Width = 500 };

        if (media.Count > 0)
        {
            var coverPath = Path.Combine(TripStore.MediaDir(_trip.Id), media[0]);
            if (File.Exists(coverPath) && !IsVideo(media[0]))
            {
                var cover = new Border { Height = 170, CornerRadius = new CornerRadius(12), Background = ColorBrush(0xFFF1F0EC) };
                cover.Child = new Image { Source = new BitmapImage(new Uri(coverPath)), Stretch = Stretch.UniformToFill };
                cover.Tapped += (_, _) => OpenViewer(media, 0);
                sp.Children.Add(cover);
            }
            else
            {
                var box = new Border { Height = 80, CornerRadius = new CornerRadius(12), Background = ColorBrush(0xFF1C1C1A) };
                box.Child = new FontIcon { Glyph = "\uE768", FontSize = 26, Foreground = new SolidColorBrush(Microsoft.UI.Colors.White) };
                box.Tapped += (_, _) => OpenViewer(media, 0);
                sp.Children.Add(box);
            }
        }

        sp.Children.Add(new TextBlock { Text = it.Place, FontSize = 22, FontWeight = Microsoft.UI.Text.FontWeights.Bold, TextWrapping = TextWrapping.Wrap });
        sp.Children.Add(new TextBlock
        {
            Text = $"{_selDate}  {it.TimeStart}{(string.IsNullOrEmpty(it.TimeEnd) ? "" : "–" + it.TimeEnd)}",
            FontSize = 13, Foreground = ColorBrush(0xFF57544D), FontWeight = Microsoft.UI.Text.FontWeights.Medium,
        });

        var pills = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 6 };
        pills.Children.Add(Pill(KindName(it.Kind), Color(0xFFF1F0EC), Color(0xFF57544D)));
        if (it.Kind == EntryKind.Transport && !string.IsNullOrEmpty(it.TransportMode))
            pills.Children.Add(Pill(ModeName(it.TransportMode), Color(0xFFF1F0EC), Color(0xFF57544D)));
        if (it.Cost > 0) pills.Children.Add(Pill($"¥{Fmt.Money(it.Cost)}", Color(0xFFF1F0EC), Color(0xFFA63D2A)));
        sp.Children.Add(pills);

        if (it.Coord != null)
        {
            var btn = new Button
            {
                Content = $"{L("entry.navigate")} · {it.Coord.Lat:0.####}, {it.Coord.Lng:0.####}",
                FontSize = 12, Padding = new Thickness(10, 4, 10, 4), CornerRadius = new CornerRadius(8),
                Background = ColorBrush(0xFFE1EFF4), Foreground = ColorBrush(0xFF0B6B8A), BorderThickness = new Thickness(0),
                HorizontalAlignment = HorizontalAlignment.Left,
            };
            var lng = it.Coord.Lng;
            var lat = it.Coord.Lat;
            btn.Click += (_, _) => _ = Launcher.LaunchUriAsync(new Uri($"https://uri.amap.com/marker?position={lng},{lat}&coordinate=wgs84&callnative=1"));
            sp.Children.Add(btn);
        }

        var hasNotes = it.NoteBlocks.Any(b => (b.Type == "text" && !string.IsNullOrWhiteSpace(b.Content)) || !string.IsNullOrEmpty(b.Media));
        if (hasNotes)
        {
            sp.Children.Add(new Border { Height = 1, Background = ColorBrush(0xFFE4E2DC), Margin = new Thickness(0, 4, 0, 4) });
            sp.Children.Add(new TextBlock { Text = L("entry.note"), FontSize = 12, Foreground = ColorBrush(0xFF8A867C) });
            foreach (var nb in it.NoteBlocks)
            {
                if (nb.Type == "text" && !string.IsNullOrWhiteSpace(nb.Content))
                {
                    sp.Children.Add(new TextBlock
                    {
                        Text = nb.Content, FontSize = 13.5, Foreground = ColorBrush(0xFF1C1B18),
                        TextWrapping = TextWrapping.Wrap, LineHeight = 22,
                    });
                }
                else if (!string.IsNullOrEmpty(nb.Media))
                {
                    var name = nb.Media!;
                    var path = Path.Combine(TripStore.MediaDir(_trip.Id), name);
                    if (!File.Exists(path)) continue;
                    if (nb.Type == "video" || IsVideo(name))
                    {
                        sp.Children.Add(BuildVideoPlayer(path, 480, 270));
                    }
                    else
                    {
                        var img = new Image
                        {
                            Source = new BitmapImage(new Uri(path)), Stretch = Stretch.Uniform,
                            HorizontalAlignment = HorizontalAlignment.Stretch, MaxHeight = 360,
                        };
                        var tap = new Border { CornerRadius = new CornerRadius(8), Child = img };
                        var idx = Math.Max(0, media.IndexOf(name));
                        tap.Tapped += (_, _) => OpenViewer(media, idx);
                        sp.Children.Add(tap);
                    }
                }
            }
        }
        return new ScrollViewer { Content = sp, VerticalScrollBarVisibility = ScrollBarVisibility.Auto, MaxHeight = 560 };
    }

    static UIElement Pill(string text, Windows.UI.Color bg, Windows.UI.Color fg)
    {
        var b = new Border
        {
            Background = new SolidColorBrush(bg), CornerRadius = new CornerRadius(8),
            Padding = new Thickness(9, 4, 9, 4),
            Child = new TextBlock { Text = text, FontSize = 12, Foreground = new SolidColorBrush(fg) },
        };
        return b;
    }

    static UIElement BuildVideoPlayer(string path, double width, double height)
    {
        var mp = new Windows.Media.Playback.MediaPlayer { IsLoopingEnabled = true, IsMuted = true, AutoPlay = true };
        mp.Source = Windows.Media.Core.MediaSource.CreateFromUri(new Uri(path));
        var el = new MediaPlayerElement
        {
            AreTransportControlsEnabled = false,
            Width = width,
            Height = height,
            Stretch = Stretch.Uniform,
        };
        el.SetMediaPlayer(mp);
        return el;
    }

    // ── 全屏媒体查看（左右翻页、图片可缩放、视频/动图自动播放）──
    void OpenViewer(List<string> media, int startIndex)
    {
        if (media.Count == 0) return;
        var idx = Math.Clamp(startIndex, 0, media.Count - 1);
        var host = new Grid { Width = 720, Height = 520, Background = new SolidColorBrush(Microsoft.UI.Colors.Black) };
        var contentHost = new Grid();
        var counter = new TextBlock
        {
            Foreground = new SolidColorBrush(Microsoft.UI.Colors.White), FontSize = 13,
            HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Top,
            Margin = new Thickness(0, 10, 0, 0),
        };
        var prev = new Button
        {
            Content = new FontIcon { Glyph = "\uE76B", FontSize = 16 },
            HorizontalAlignment = HorizontalAlignment.Left, VerticalAlignment = VerticalAlignment.Center,
            Margin = new Thickness(10, 0, 0, 0), BorderThickness = new Thickness(0),
            Background = new SolidColorBrush(Windows.UI.Color.FromArgb(120, 0, 0, 0)),
            Foreground = new SolidColorBrush(Microsoft.UI.Colors.White),
        };
        var next = new Button
        {
            Content = new FontIcon { Glyph = "\uE76C", FontSize = 16 },
            HorizontalAlignment = HorizontalAlignment.Right, VerticalAlignment = VerticalAlignment.Center,
            Margin = new Thickness(0, 0, 10, 0), BorderThickness = new Thickness(0),
            Background = new SolidColorBrush(Windows.UI.Color.FromArgb(120, 0, 0, 0)),
            Foreground = new SolidColorBrush(Microsoft.UI.Colors.White),
        };

        void Show(int i)
        {
            idx = Math.Clamp(i, 0, media.Count - 1);
            counter.Text = $"{idx + 1} / {media.Count}";
            var name = media[idx];
            var path = Path.Combine(TripStore.MediaDir(_trip.Id), name);
            contentHost.Children.Clear();
            if (IsVideo(name))
            {
                contentHost.Children.Add(BuildVideoPlayer(path, 720, 520));
            }
            else
            {
                var img = new Image { Stretch = Stretch.Uniform };
                if (File.Exists(path)) img.Source = new BitmapImage(new Uri(path));
                contentHost.Children.Add(new ScrollViewer
                {
                    ZoomMode = ZoomMode.Enabled,
                    MinZoomFactor = 1f,
                    MaxZoomFactor = 4f,
                    HorizontalScrollBarVisibility = ScrollBarVisibility.Auto,
                    VerticalScrollBarVisibility = ScrollBarVisibility.Auto,
                    Content = img,
                });
            }
        }

        prev.Click += (_, _) => { if (idx > 0) Show(idx - 1); };
        next.Click += (_, _) => { if (idx < media.Count - 1) Show(idx + 1); };

        host.Children.Add(contentHost);
        host.Children.Add(counter);
        host.Children.Add(prev);
        host.Children.Add(next);
        Show(idx);

        var dlg = new ContentDialog
        {
            XamlRoot = Content.XamlRoot,
            Content = host,
            CloseButtonText = Localization.L.T("common.close"),
            DefaultButton = ContentDialogButton.Close,
        };
        dlg.Resources["ContentDialogMaxWidth"] = 800d;
        _ = dlg.ShowAsync();
    }

    // ── 动作 ──
    void OnBack(object sender, RoutedEventArgs e) => Frame.GoBack();

    void OnAddEntry(object sender, RoutedEventArgs e) => EditItem(null);

    void EditItem(TripItem? existing)
    {
        var date = existing == null
            ? _selDate
            : _trip.Days.FirstOrDefault(d => d.Items.Any(x => x.Id == existing.Id))?.Date ?? _selDate;
        var dlg = new EntryDialog(_trip.Id, date, existing) { XamlRoot = App.MWindow!.Content.XamlRoot! };
        _ = dlg.ShowAsync();
        dlg.Closed += (_, _) =>
        {
            if (dlg.Result == null) return;
            _trip.UpsertItem(dlg.ResultDate, dlg.Result);
            _selDate = dlg.ResultDate;
            Persist();
        };
    }

    async void OnExport(object sender, RoutedEventArgs e)
    {
        var picker = new FileSavePicker();
        WinRT.Interop.InitializeWithWindow.Initialize(picker, WinRT.Interop.WindowNative.GetWindowHandle(App.MWindow));
        picker.SuggestedFileName = _trip.Title;
        picker.FileTypeChoices.Add("Miles 计划包", new List<string> { ".tripbook" });
        var file = await picker.PickSaveFileAsync();
        if (file == null) return;
        await Windows.Storage.FileIO.WriteBytesAsync(file, TripStore.ExportBundle(new[] { _trip }));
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
        CornerRadius = new CornerRadius(12),
        Padding = new Thickness(14),
        BorderBrush = new SolidColorBrush(Color(0xFFE4E2DC)),
        BorderThickness = new Thickness(1),
    };

    static Windows.UI.Color Color(uint rgb) => new()
    { A = 255, R = (byte)(rgb >> 16), G = (byte)((rgb >> 8) & 0xFF), B = (byte)(rgb & 0xFF) };

    static SolidColorBrush ColorBrush(uint rgb) => new(Color(rgb));

    static string KindGlyph(EntryKind k) => k switch
    {
        EntryKind.Transport => "\uE839",
        EntryKind.Activity => "\uE7B3",
        EntryKind.Meal => "\uE7D8",
        _ => "\uE8A5",
    };

    static string KindName(EntryKind k) => Localization.L.T("kind." + k.ToString().ToLowerInvariant());

    static string ModeName(string m) => m switch
    {
        "bus" or "taxi" or "train" or "flight" or "walk" or "other" => Localization.L.T("mode." + m),
        _ => m,
    };
}
