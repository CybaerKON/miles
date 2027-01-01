using System.Globalization;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;
using Microsoft.UI.Xaml.Media.Imaging;
using Windows.Storage.Pickers;
using TripBook.Data;
using TripBook.Models;
using TripBook.Util;

namespace TripBook.Pages;

/// 条目新建/编辑：日期 CalendarDatePicker、时间 12 小时 TimePicker、数字键入即校验；
/// 备注为有序块（文字 / 图片 / 视频）可任意穿插、块间可插入（图文混排）。
public sealed partial class EntryDialog : ContentDialog
{
    record BlockDraft(string Type, string Text, string Media);

    readonly string _tripId;
    readonly TripItem? _existing;
    readonly List<BlockDraft> _blocks = new();
    readonly List<string> _copied = new();
    bool _internal;

    public TripItem? Result { get; private set; }
    public string ResultDate { get; private set; } = "";

    public EntryDialog(string tripId, string date, TripItem? existing)
    {
        _tripId = tripId;
        _existing = existing;
        InitializeComponent();
        var L = Localization.L.T;
        Title = existing == null ? L("entry.add") : L("entry.edit");
        PrimaryButtonText = L("common.save");
        SecondaryButtonText = L("common.cancel");
        DpDate.Header = L("entry.date");
        DpDate.PlaceholderText = L("plan.pickDate");
        TxStartLabel.Text = L("entry.timeStart");
        CbHasEnd.Content = L("entry.schedule");
        TbPlace.Header = L("entry.place");
        TbPlace.PlaceholderText = L("entry.placeHint");
        CbKind.Header = L("entry.kind");
        CbMode.Header = L("entry.transportMode");
        TbCost.Header = L("entry.cost");
        TbCoord.Header = L("entry.coord");
        TbCoord.PlaceholderText = L("entry.coordHint");
        TxNoteLabel.Text = L("entry.noteBlocks");
        TxNoteEmpty.Text = L("entry.noteEmpty");
        BtnAddText.Content = L("entry.addText");
        BtnAddImage.Content = L("entry.addImage");
        BtnAddVideo.Content = L("entry.addVideo");
        for (var i = 0; i < CbKind.Items.Count; i++)
            if (CbKind.Items[i] is ComboBoxItem it && it.Tag is string tag) it.Content = L("kind." + tag);
        for (var i = 0; i < CbMode.Items.Count; i++)
            if (CbMode.Items[i] is ComboBoxItem it && it.Tag is string tag) it.Content = L("mode." + tag);

        var initDate = DateTime.TryParse(date, out var dt) ? dt.Date : DateTime.Today;
        DpDate.Date = new DateTimeOffset(initDate);
        TpStart.Time = ParseTime(existing?.TimeStart ?? DateTime.Now.ToString("HH:mm"));
        TpEnd.Time = ParseTime(existing?.TimeEnd ?? existing?.TimeStart ?? "10:00");
        if (existing != null)
        {
            CbHasEnd.IsChecked = !string.IsNullOrEmpty(existing.TimeEnd);
            TbPlace.Text = existing.Place;
            TbCost.Text = existing.Cost > 0 ? Fmt.Money(existing.Cost) : "";
            TbCoord.Text = existing.Coord != null
                ? $"{existing.Coord.Lat.ToString("0.####", CultureInfo.InvariantCulture)},{existing.Coord.Lng.ToString("0.####", CultureInfo.InvariantCulture)}"
                : "";
            SelectCombo(CbKind, existing.Kind.ToString().ToLowerInvariant());
            if (existing.TransportMode != null) SelectCombo(CbMode, existing.TransportMode);
            foreach (var nb in existing.NoteBlocks)
                _blocks.Add(new BlockDraft(nb.Type, nb.Content ?? "", nb.Media ?? ""));
            if (_blocks.Count == 0) _blocks.Add(new BlockDraft("text", "", ""));
        }
        else
        {
            _blocks.Add(new BlockDraft("text", "", ""));
        }
        PrimaryButtonClick += OnSave;
        Closed += (_, _) => CleanupUnused();
        RebuildBlocks();
        UpdateKindVisibility();
        SyncErrLabels();
    }

    static TimeSpan ParseTime(string hhmm)
    {
        var p = hhmm.Split(':');
        if (p.Length == 2 && int.TryParse(p[0], out var h) && int.TryParse(p[1], out var m))
            return new TimeSpan(Math.Clamp(h, 0, 23), Math.Clamp(m, 0, 59), 0);
        return new TimeSpan(9, 0, 0);
    }

    static string FormatTime(TimeSpan t) => $"{t.Hours:00}:{t.Minutes:00}";

    static void SelectCombo(ComboBox cb, string tag)
    {
        for (var i = 0; i < cb.Items.Count; i++)
            if (cb.Items[i] is ComboBoxItem it && (string?)it.Tag == tag) { cb.SelectedIndex = i; return; }
    }

    void OnEndToggle(object sender, RoutedEventArgs e)
    {
        if (TpEnd == null) return;
        TpEnd.Visibility = CbHasEnd.IsChecked == true ? Visibility.Visible : Visibility.Collapsed;
    }

    void OnKindChanged(object sender, SelectionChangedEventArgs e) => UpdateKindVisibility();

    void UpdateKindVisibility()
    {
        if (CbMode == null) return;
        var isTransport = CbKind?.SelectedItem is ComboBoxItem it && (string?)it.Tag == "transport";
        CbMode.Visibility = isTransport ? Visibility.Visible : Visibility.Collapsed;
    }

    // ── 数字输入：键入即净化 + 实时错误提示 ──
    void OnCostChanged(object sender, TextChangedEventArgs e)
    {
        if (_internal) return;
        var clean = InputRules.SanitizeDecimal(TbCost.Text);
        if (clean != TbCost.Text)
        {
            _internal = true;
            var pos = TbCost.SelectionStart;
            TbCost.Text = clean;
            TbCost.SelectionStart = Math.Min(pos, clean.Length);
            _internal = false;
        }
        SetErr(TxCostErr, TbCost.Text.Length > 0 && !InputRules.ValidMoney(TbCost.Text) ? "val.money" : null);
    }

    void OnCoordChanged(object sender, TextChangedEventArgs e)
    {
        if (_internal) return;
        var clean = InputRules.SanitizeCoord(TbCoord.Text);
        if (clean != TbCoord.Text)
        {
            _internal = true;
            var pos = TbCoord.SelectionStart;
            TbCoord.Text = clean;
            TbCoord.SelectionStart = Math.Min(pos, clean.Length);
            _internal = false;
        }
        SetErr(TxCoordErr, InputRules.CoordErrorKey(TbCoord.Text));
    }

    void SyncErrLabels()
    {
        SetErr(TxCostErr, TbCost.Text.Length > 0 && !InputRules.ValidMoney(TbCost.Text) ? "val.money" : null);
        SetErr(TxCoordErr, InputRules.CoordErrorKey(TbCoord.Text));
    }

    static void SetErr(TextBlock tb, string? key)
    {
        if (key == null)
        {
            tb.Visibility = Visibility.Collapsed;
            tb.Text = "";
        }
        else
        {
            tb.Text = Localization.L.T(key);
            tb.Visibility = Visibility.Visible;
        }
    }

    // ── 备注块编辑器 ──
    void RebuildBlocks()
    {
        BlocksPanel.Children.Clear();
        TxNoteEmpty.Visibility = _blocks.Count == 0 ? Visibility.Visible : Visibility.Collapsed;
        for (var i = 0; i < _blocks.Count; i++)
        {
            var idx = i;
            var outer = new StackPanel { Spacing = 2 };
            var grid = new Grid();
            grid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            grid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Auto) });
            grid.Children.Add(BuildBlockContent(_blocks[i], idx));

            var del = new Button
            {
                Content = new FontIcon { Glyph = "\uE711", FontSize = 11 },
                Padding = new Thickness(6),
                Margin = new Thickness(6, 0, 0, 0),
                VerticalAlignment = VerticalAlignment.Top,
                Background = new SolidColorBrush(Microsoft.UI.Colors.Transparent),
                BorderThickness = new Thickness(0),
            };
            ToolTipService.SetToolTip(del, Localization.L.T("entry.removeBlock"));
            del.Click += (_, _) => RemoveBlock(idx);
            Grid.SetColumn(del, 1);
            grid.Children.Add(del);
            outer.Children.Add(grid);

            if (idx < _blocks.Count - 1)
            {
                var ins = new Button
                {
                    Content = $"+ {Localization.L.T("entry.insertHere")}",
                    FontSize = 11,
                    Padding = new Thickness(8, 2, 8, 2),
                    Background = new SolidColorBrush(Microsoft.UI.Colors.Transparent),
                    BorderThickness = new Thickness(0),
                };
                var menu = new MenuFlyout();
                var miText = new MenuFlyoutItem { Text = Localization.L.T("entry.insertText") };
                miText.Click += (_, _) => InsertText(idx + 1);
                var miImg = new MenuFlyoutItem { Text = Localization.L.T("entry.insertImage") };
                miImg.Click += (_, _) => PickImages(idx + 1);
                var miVid = new MenuFlyoutItem { Text = Localization.L.T("entry.insertVideo") };
                miVid.Click += (_, _) => PickVideos(idx + 1);
                menu.Items.Add(miText);
                menu.Items.Add(miImg);
                menu.Items.Add(miVid);
                ins.Flyout = menu;
                outer.Children.Add(ins);
            }
            BlocksPanel.Children.Add(outer);
        }
    }

    UIElement BuildBlockContent(BlockDraft d, int idx)
    {
        if (d.Type == "text")
        {
            var tb = new TextBox
            {
                AcceptsReturn = true,
                TextWrapping = TextWrapping.Wrap,
                MinHeight = 64,
                MaxHeight = 160,
                Text = d.Text,
                PlaceholderText = Localization.L.T("entry.addText"),
            };
            tb.TextChanged += (_, _) =>
            {
                if (idx < _blocks.Count) _blocks[idx] = _blocks[idx] with { Text = tb.Text };
            };
            return tb;
        }
        var path = Path.Combine(TripStore.MediaDir(_tripId), d.Media);
        var row = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8 };
        var thumb = new Border
        {
            Width = 64,
            Height = 64,
            CornerRadius = new CornerRadius(6),
            Background = new SolidColorBrush(Microsoft.UI.Colors.LightGray),
        };
        if (d.Type == "video" || !File.Exists(path))
        {
            thumb.Child = new FontIcon { Glyph = d.Type == "video" ? "\uE714" : "\uE8B9", FontSize = 20 };
        }
        else
        {
            thumb.Child = new Image { Source = new BitmapImage(new Uri(path)), Stretch = Stretch.UniformToFill };
        }
        row.Children.Add(thumb);
        row.Children.Add(new TextBlock
        {
            Text = Localization.L.T(d.Type == "video" ? "entry.addVideo" : "entry.addImage"),
            VerticalAlignment = VerticalAlignment.Center,
            Foreground = new SolidColorBrush(Windows.UI.Color.FromArgb(255, 0x57, 0x54, 0x4D)),
            FontSize = 12,
        });
        return row;
    }

    void RemoveBlock(int i)
    {
        if (i < 0 || i >= _blocks.Count) return;
        var name = _blocks[i].Media;
        _blocks.RemoveAt(i);
        DeleteIfUnused(name);
        RebuildBlocks();
    }

    void DeleteIfUnused(string? name)
    {
        if (string.IsNullOrEmpty(name) || !_copied.Contains(name)) return;
        if (_blocks.Any(b => b.Media == name)) return;
        try { File.Delete(Path.Combine(TripStore.MediaDir(_tripId), name)); } catch { /* ignore */ }
        _copied.Remove(name);
    }

    void CleanupUnused()
    {
        foreach (var name in _copied.ToList())
            if (!_blocks.Any(b => b.Media == name))
            {
                try { File.Delete(Path.Combine(TripStore.MediaDir(_tripId), name)); } catch { /* ignore */ }
                _copied.Remove(name);
            }
    }

    void InsertText(int at)
    {
        _blocks.Insert(Math.Clamp(at, 0, _blocks.Count), new BlockDraft("text", "", ""));
        RebuildBlocks();
    }

    void OnAddText(object sender, RoutedEventArgs e) => InsertText(_blocks.Count);
    async void OnAddImage(object sender, RoutedEventArgs e) => await PickImagesAsync(_blocks.Count);
    async void OnAddVideo(object sender, RoutedEventArgs e) => await PickVideosAsync(_blocks.Count);

    async Task PickImages(int at) => await PickImagesAsync(at);
    async Task PickVideos(int at) => await PickVideosAsync(at);

    async Task PickImagesAsync(int at)
    {
        var picker = new FileOpenPicker();
        WinRT.Interop.InitializeWithWindow.Initialize(picker, WinRT.Interop.WindowNative.GetWindowHandle(App.MWindow));
        foreach (var ext in new[] { ".jpg", ".jpeg", ".png", ".webp", ".gif", ".bmp", ".heic" }) picker.FileTypeFilter.Add(ext);
        var files = await picker.PickMultipleFilesAsync();
        if (files == null || files.Count == 0) return;
        var pos = Math.Clamp(at, 0, _blocks.Count);
        foreach (var f in files)
        {
            var name = CopyIntoMedia(f);
            if (name == null) continue;
            _blocks.Insert(pos++, new BlockDraft("image", "", name));
        }
        RebuildBlocks();
    }

    async Task PickVideosAsync(int at)
    {
        var picker = new FileOpenPicker();
        WinRT.Interop.InitializeWithWindow.Initialize(picker, WinRT.Interop.WindowNative.GetWindowHandle(App.MWindow));
        foreach (var ext in new[] { ".mp4", ".mov", ".m4v", ".webm" }) picker.FileTypeFilter.Add(ext);
        var files = await picker.PickMultipleFilesAsync();
        if (files == null || files.Count == 0) return;
        var pos = Math.Clamp(at, 0, _blocks.Count);
        foreach (var f in files)
        {
            var name = CopyIntoMedia(f);
            if (name == null) continue;
            _blocks.Insert(pos++, new BlockDraft("video", "", name));
        }
        RebuildBlocks();
    }

    string? CopyIntoMedia(Windows.Storage.StorageFile f)
    {
        try
        {
            var dir = TripStore.MediaDir(_tripId);
            Directory.CreateDirectory(dir);
            var ext = Path.GetExtension(f.Name).ToLowerInvariant();
            var name = Guid.NewGuid().ToString("N") + ext;
            File.Copy(f.Path, Path.Combine(dir, name));
            _copied.Add(name);
            return name;
        }
        catch { return null; }
    }

    void OnSave(ContentDialog sender, ContentDialogButtonClickEventArgs args)
    {
        var L = Localization.L.T;
        string? err = null;
        var date = DpDate.Date?.DateTime.Date;
        var place = TbPlace.Text.Trim();
        if (date == null) err = L("plan.pickDate");
        else if (place.Length == 0) err = L("val.required");
        else if (!InputRules.ValidMoney(TbCost.Text)) err = L("val.money");
        else if (InputRules.CoordErrorKey(TbCoord.Text) is string ck) err = L(ck);
        if (err != null)
        {
            TxFormErr.Text = err;
            TxFormErr.Visibility = Visibility.Visible;
            args.Cancel = true;
            return;
        }

        var start = FormatTime(TpStart.Time);
        string? end = CbHasEnd.IsChecked == true ? FormatTime(TpEnd.Time) : null;
        var kind = CbKind.SelectedItem is ComboBoxItem ki && ki.Tag is string ks && Enum.TryParse<EntryKind>(ks, true, out var k) ? k : EntryKind.Activity;
        string? mode = kind == EntryKind.Transport && CbMode.SelectedItem is ComboBoxItem mi && mi.Tag is string ms ? ms : null;
        var blocks = new List<NoteBlock>();
        foreach (var b in _blocks)
        {
            if (b.Type == "text")
            {
                var tx = b.Text.Trim();
                if (tx.Length > 0) blocks.Add(new NoteBlock("text", tx));
            }
            else if (!string.IsNullOrEmpty(b.Media))
            {
                blocks.Add(new NoteBlock(b.Type, null, b.Media));
            }
        }
        Result = new TripItem(
            _existing?.Id ?? Guid.NewGuid().ToString("N"),
            kind, start, end, place, InputRules.ParseCoord(TbCoord.Text),
            InputRules.ParseMoney(TbCost.Text), mode, blocks,
            DateTime.Now.ToString("yyyy-MM-dd'T'HH:mm:sszzz"));
        ResultDate = date!.Value.ToString("yyyy-MM-dd");
    }
}
