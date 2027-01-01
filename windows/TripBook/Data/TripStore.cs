using System.Text.Json;
using TripBook.Models;

namespace TripBook.Data;

/// R6：每次旅程一个独立目录 %LOCALAPPDATA%\TripBook\trips\<id>\trip.json；删除计划=删目录。
public static class TripStore
{
    private static readonly JsonSerializerOptions Json = new()
    {
        WriteIndented = true,
        PropertyNameCaseInsensitive = true,
    };

    public static string Root => Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "TripBook");

    private static string TripDir(string id) => Path.Combine(Root, "trips", id);

    public static List<Trip> LoadAll()
    {
        var dir = Path.Combine(Root, "trips");
        if (!Directory.Exists(dir)) return [];
        return Directory.GetFiles(dir, "trip.json", SearchOption.AllDirectories)
            .Select(f => JsonSerializer.Deserialize<Trip>(File.ReadAllText(f), Json)!)
            .OrderByDescending(t => t.DateStart).ToList();
    }

    public static void Save(Trip trip)
    {
        Directory.CreateDirectory(TripDir(trip.Id));
        File.WriteAllText(Path.Combine(TripDir(trip.Id), "trip.json"),
            JsonSerializer.Serialize(trip, Json));
    }

    public static void Delete(string id)
    {
        var d = TripDir(id);
        if (Directory.Exists(d)) Directory.Delete(d, recursive: true);
    }
}
