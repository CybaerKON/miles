using System.Text.Json;
using TripBook.Models;

namespace TripBook.Data;

/// R6：每次旅程独立目录 trips/<id>/trip.json + media/；另管全局 settings。
public static class TripStore
{
    static readonly JsonSerializerOptions Json = new()
    {
        WriteIndented = true,
        PropertyNameCaseInsensitive = true,
    };

    public static string Root => Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "TripBook");
    public static string TripsDir => Path.Combine(Root, "trips");
    public static string LangsDir => Path.Combine(Root, "langs");
    public static string MediaDir(string tripId) => Path.Combine(TripsDir, tripId, "media");
    static string SettingsPath => Path.Combine(Root, "settings.json");

    public static Dictionary<string, string> LoadSettings()
    {
        try
        {
            return JsonSerializer.Deserialize<Dictionary<string, string>>(File.ReadAllText(SettingsPath))
                   ?? new Dictionary<string, string>();
        }
        catch { return new Dictionary<string, string>(); }
    }

    public static void SaveSettings(Dictionary<string, string> s)
    {
        Directory.CreateDirectory(Root);
        File.WriteAllText(SettingsPath, JsonSerializer.Serialize(s, Json));
    }

    public static Trip? Load(string id)
    {
        var f = Path.Combine(TripsDir, id, "trip.json");
        return File.Exists(f) ? TryLoad(f) : null;
    }

    public static List<Trip> LoadAll()
    {
        if (!Directory.Exists(TripsDir)) return [];
        return Directory.GetFiles(TripsDir, "trip.json", SearchOption.AllDirectories)
            .Select(TryLoad)
            .Where(t => t != null).Select(t => t!)
            .OrderByDescending(t => t.DateStart).ToList();
    }

    static Trip? TryLoad(string f)
    {
        try { return JsonSerializer.Deserialize<Trip>(File.ReadAllText(f), Json); }
        catch { return null; }
    }

    public static void Save(Trip trip)
    {
        var dir = Path.Combine(TripsDir, trip.Id);
        Directory.CreateDirectory(dir);
        File.WriteAllText(Path.Combine(dir, "trip.json"), JsonSerializer.Serialize(trip, Json));
    }

    public static void Delete(string id)
    {
        var d = Path.Combine(TripsDir, id);
        if (Directory.Exists(d)) Directory.Delete(d, recursive: true);
    }

    public static string Export(Trip trip) => JsonSerializer.Serialize(trip, Json);

    public static Trip? Import(string json)
    {
        try
        {
            var t = JsonSerializer.Deserialize<Trip>(json, Json);
            if (t == null || string.IsNullOrEmpty(t.Id)) return null;
            if (Load(t.Id) != null) // 撞 id → 存为副本
            {
                t.Id = Guid.NewGuid().ToString("N");
                t.Title = t.Title + "（导入副本）";
            }
            Save(t);
            return t;
        }
        catch { return null; }
    }
}
