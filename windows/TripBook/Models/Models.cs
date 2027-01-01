using System.Text.Json.Serialization;

namespace TripBook.Models;

// 与 specs/data-schema-v1.md 同构；JSON 字段 snake_case 对齐各端

public enum EntryKind { Activity, Transport, Meal, Other }

public record Coord(double Lat, double Lng, string Source = "amap");

public record NoteBlock(
    [property: JsonPropertyName("type")] string Type,
    [property: JsonPropertyName("content")] string? Content = null,
    [property: JsonPropertyName("media")] string? Media = null);

public record TripItem(
    [property: JsonPropertyName("id")] string Id,
    [property: JsonPropertyName("kind")] EntryKind Kind,
    [property: JsonPropertyName("time_start")] string TimeStart,
    [property: JsonPropertyName("time_end")] string? TimeEnd,
    [property: JsonPropertyName("place")] string Place,
    [property: JsonPropertyName("coord")] Coord? Coord,
    [property: JsonPropertyName("cost")] long Cost,
    [property: JsonPropertyName("transport_mode")] string? TransportMode,
    [property: JsonPropertyName("note_blocks")] List<NoteBlock> NoteBlocks,
    [property: JsonPropertyName("updated_at")] string UpdatedAt);

public record Day(
    [property: JsonPropertyName("date")] string Date,
    [property: JsonPropertyName("items")] List<TripItem> Items);

public record Trip(
    [property: JsonPropertyName("id")] string Id,
    [property: JsonPropertyName("title")] string Title,
    [property: JsonPropertyName("date_start")] string DateStart,
    [property: JsonPropertyName("date_end")] string? DateEnd,
    [property: JsonPropertyName("created_at")] string CreatedAt,
    [property: JsonPropertyName("updated_at")] string UpdatedAt,
    [property: JsonPropertyName("days")] List<Day> Days)
{
    public long TotalCost => Days.Sum(d => d.Items.Sum(i => i.Cost));
    public int ItemCount => Days.Sum(d => d.Items.Count);
    public int PhotoCount => Days.Sum(d => d.Items.Sum(i => i.NoteBlocks.Count(b => b.Type == "image")));

    /// R11：date + time_start 自动排序扁平视图
    public IEnumerable<(string Date, TripItem Item)> SortedItems() =>
        Days.OrderBy(d => d.Date).SelectMany(d => d.Items.OrderBy(i => i.time_start), (d, i) => (d.Date, i));

    public Day EnsureDay(string date)
    {
        var day = Days.FirstOrDefault(d => d.Date == date);
        if (day == null) { day = new Day(date, new List<TripItem>()); Days.Add(day); }
        return day;
    }

    public void UpsertItem(string date, TripItem item)
    {
        foreach (var d in Days)
        {
            var old = d.Items.FirstOrDefault(x => x.Id == item.Id);
            if (old != null)
            {
                if (d.Date == date) d.Items[d.Items.IndexOf(old)] = item;
                else { d.Items.Remove(old); EnsureDay(date).Items.Add(item); }
                SortAll(); Touch(); return;
            }
        }
        EnsureDay(date).Items.Add(item);
        SortAll(); Touch();
    }

    public bool RemoveItem(string id)
    {
        foreach (var d in Days)
        {
            var old = d.Items.FirstOrDefault(x => x.Id == id);
            if (old != null) { d.Items.Remove(old); if (d.Items.Count == 0) Days.Remove(d); Touch(); return true; }
        }
        return false;
    }

    public void SortAll()
    {
        foreach (var d in Days) d.Items.Sort((a, b) => string.CompareOrdinal(a.TimeStart, b.TimeStart));
        Days.Sort((a, b) => string.CompareOrdinal(a.Date, b.Date));
    }

    void Touch() => UpdatedAt = DateTime.Now.ToString("yyyy-MM-dd'T'HH:mm:sszzz");
}
