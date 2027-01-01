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
}
