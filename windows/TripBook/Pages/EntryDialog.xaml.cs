using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using TripBook.Data;
using TripBook.Models;

namespace TripBook.Pages;

/// 条目新建/编辑对话框。M1 编辑形态：一个文字块（在前）+ 若干图片块（在后），顺序固定；
/// 富混排（文图任意穿插）排 M2。图片复制进该计划独立 media/ 目录（R6）。
public sealed partial class EntryDialog : ContentDialog
{
    readonly string _tripId;
    readonly TripItem? _existing;
    readonly string _origDate;
    readonly List<string> _photos = new();   // 已复制到 media/ 的文件名
    bool _validated;

    public TripItem? Result { get; private set; }
    public string ResultDate { get; private set; } = "";

    public EntryDialog(string tripId, string date, TripItem? existing)
    {
        _tripId = tripId; _existing = existing; _origDate = existing == null ? date : date;
        InitializeComponent();
        Title = existing == null ? Localization.L.T("entry.add") : Localization.L.T("entry.edit");
        PrimaryButtonText = Localization.L.T("common.save");
        SecondaryButtonText = Localization.L.T("common.cancel");
        PrimaryButtonClick += OnSave;
        SecondaryButtonClick += OnCancel;
        TbDate.Text = date;
        if (existing != null)
        {
            TbDate.Text = date;
            TbStart.Text = existing.TimeStart;
            TbEnd.Text = existing.TimeEnd ?? "";
            TbPlace.Text = existing.Place;
            TbCost.Text = existing.Cost > 0 ? existing.Cost.ToString() : "";
            TbCoord.Text = existing.Coord != null ? $"{existing.Coord.Lat},{existing.Coord.Lng}" : "";
            var text = existing.NoteBlocks.FirstOrDefault(b => b.Type == "text")?.Content ?? "";
            TbNote.Text = text;
            _photos = existing.NoteBlocks.Where(b => b.Type == "image" && b.Media != null)
                .Select(b => b.Media!).ToList();
            for (var i = 0; i < CbKind.Items.Count; i++)
                if ((string)((ComboBoxItem)CbKind.Items[i]).Tag == existing.Kind.ToString().ToLowerInvariant())
                { CbKind.SelectedIndex = i; break; }
            if (existing.TransportMode != null)
                for (var i = 0; i < CbMode.Items.Count; i++)
                    if ((string)((ComboBoxItem)CbMode.Items[i]).Tag == existing.TransportMode)
                    { CbMode.SelectedIndex = i; break; }
            UpdatePhotoLabel();
        }
    }

    void OnKindChanged(object sender, SelectionChangedEventArgs e)
    {
        if (CbKind.SelectedItem is ComboBoxItem it)
            CbMode.Visibility = (string)it.Tag == "transport" ? Visibility.Visible : Visibility.Collapsed;
    }

    async void OnAddPhoto(object sender, RoutedEventArgs e)
    {
        var picker = new Windows.Storage.Pickers.FileOpenPicker();
        WinRT.Interop.InitializeWithWindow.Initialize(picker, WinRT.Interop.WindowNative.GetWindowHandle(App.MWindow));
        picker.FileTypeFilter.Add(".jpg"); picker.FileTypeFilter.Add(".jpeg"); picker.FileTypeFilter.Add(".png"); picker.FileTypeFilter.Add(".webp");
        var files = await picker.PickMultipleFilesAsync();
        var dir = TripStore.MediaDir(_tripId);
        Directory.CreateDirectory(dir);
        foreach (var f in files)
        {
            var name = $"{Guid.NewGuid():N}{Path.GetExtension(f.Name)}";
            File.Copy(f.Path, Path.Combine(dir, name));
            _photos.Add(name);
        }
        UpdatePhotoLabel();
    }

    void UpdatePhotoLabel() => TxPhotoCount.Text = _photos.Count > 0 ? $"已选 {_photos.Count} 张" : "";

    void OnSave(ContentDialog sender, ContentDialogButtonClickEventArgs args)
    {
        var date = TbDate.Text.Trim();
        var start = TbStart.Text.Trim();
        var place = TbPlace.Text.Trim();
        if (!System.Text.RegularExpressions.Regex.IsMatch(date, @"^\d{4}-\d{2}-\d{2}$") ||
            !System.Text.RegularExpressions.Regex.IsMatch(start, @"^\d{1,2}:\d{2}$") ||
            place.Length == 0)
        { args.Cancel = true; return; }
        if (start.Length == 4) start = "0" + start;

        var kind = Enum.Parse<EntryKind>((string)((ComboBoxItem)CbKind.SelectedItem).Tag);
        var mode = kind == EntryKind.Transport ? (string)((ComboBoxItem)CbMode.SelectedItem).Tag : null;
        long cost = long.TryParse(TbCost.Text.Trim(), out var c) && c > 0 ? c : 0;

        Coord? coord = null;
        var cc = TbCoord.Text.Trim();
        if (cc.Length > 0)
        {
            var parts = cc.Split(',', ';', '，');
            if (parts.Length == 2 && double.TryParse(parts[0], out var la) && double.TryParse(parts[1], out var lo))
                coord = new Coord(la, lo);
        }

        var blocks = new List<NoteBlock>();
        if (TbNote.Text.Trim().Length > 0) blocks.Add(new NoteBlock("text", TbNote.Text.Trim()));
        foreach (var p in _photos) blocks.Add(new NoteBlock("image", null, p));

        Result = new TripItem(
            _existing?.Id ?? Guid.NewGuid().ToString("N"),
            kind, start,
            TbEnd.Text.Trim().Length > 0 ? TbEnd.Text.Trim() : null,
            place, coord, cost, mode, blocks,
            DateTime.Now.ToString("yyyy-MM-dd'T'HH:mm:sszzz"));
        ResultDate = date;
        _validated = true;
        Hide();
    }

    void OnCancel(ContentDialog sender, ContentDialogButtonClickEventArgs args)
    {
        // 未保存：清理本轮已复制的孤儿图片（仅新建且未保存时）
        if (_existing == null && !_validated)
            foreach (var p in _photos)
                try { File.Delete(Path.Combine(TripStore.MediaDir(_tripId), p)); } catch { }
    }
}
