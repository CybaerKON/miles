using System.IO.Compression;
using System.Text;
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

    // ── .tripbook 包（zip：manifest.json + trips/<id>.json + media/<file>）──

    /// 导出 1..n 个计划为 .tripbook（单个导出、所选导出、全部导出共用）。
    public static byte[] ExportBundle(IEnumerable<Trip> trips)
    {
        var list = trips.ToList();
        using var ms = new MemoryStream();
        using (var zip = new ZipArchive(ms, ZipArchiveMode.Create, true))
        {
            var sb = new StringBuilder();
            sb.Append("{\n  \"format_version\": 1,\n  \"app_version\": \"0.2.0\",\n  \"trips\": [\n");
            var mediaRefs = new Dictionary<string, string>(); // 文件名 -> tripId
            for (var i = 0; i < list.Count; i++)
            {
                var t = list[i];
                var json = JsonSerializer.Serialize(t, Json);
                var entry = zip.CreateEntry($"trips/{t.Id}.json");
                using (var w = new StreamWriter(entry.Open(), new UTF8Encoding(false))) w.Write(json);
                foreach (var d in t.Days)
                    foreach (var it in d.Items)
                        foreach (var nb in it.NoteBlocks)
                            if (!string.IsNullOrEmpty(nb.Media)) mediaRefs.TryAdd(nb.Media!, t.Id);
                var title = t.Title.Replace("\\", "\\\\").Replace("\"", "\\\"");
                sb.Append($"    {{\"id\": \"{t.Id}\", \"title\": \"{title}\", \"date_start\": \"{t.DateStart}\", \"date_end\": \"{t.DateEnd ?? ""}\", \"updated_at\": \"{t.UpdatedAt}\"}}{(i < list.Count - 1 ? "," : "")}\n");
            }
            sb.Append("  ]\n}");
            var me = zip.CreateEntry("manifest.json");
            using (var w = new StreamWriter(me.Open(), new UTF8Encoding(false))) w.Write(sb.ToString());
            foreach (var (name, tid) in mediaRefs)
            {
                if (name.Contains('/') || name.Contains("..")) continue;
                var f = Path.Combine(MediaDir(tid), name);
                if (!File.Exists(f)) continue;
                var e = zip.CreateEntry($"media/{name}");
                using var es = e.Open();
                using var fs = File.OpenRead(f);
                fs.CopyTo(es);
            }
        }
        return ms.ToArray();
    }

    /// 导入 .tripbook（zip）或旧版单本 .json；返回成功导入的计划列表。
    public static List<Trip> ImportFile(string path)
    {
        var result = new List<Trip>();
        var importedZip = false;
        try
        {
            using var zip = ZipFile.OpenRead(path);
            var jsons = new List<string>();
            var media = new Dictionary<string, byte[]>();
            foreach (var e in zip.Entries)
            {
                if (e.FullName.StartsWith("trips/") && e.FullName.EndsWith(".json"))
                {
                    using var r = new StreamReader(e.Open(), Encoding.UTF8);
                    jsons.Add(r.ReadToEnd());
                    importedZip = true;
                }
                else if (e.FullName.StartsWith("media/"))
                {
                    var n = e.FullName["media/".Length..];
                    if (n.Length > 0 && !n.Contains('/') && !n.Contains(".."))
                    {
                        using var s = e.Open();
                        using var ms = new MemoryStream();
                        s.CopyTo(ms);
                        media[n] = ms.ToArray();
                    }
                }
            }
            foreach (var js in jsons)
            {
                var t = ImportJson(js, media);
                if (t != null) result.Add(t);
            }
        }
        catch { /* 不是 zip，按裸 JSON 试 */ }
        if (!importedZip && result.Count == 0)
        {
            try
            {
                var t = ImportJson(File.ReadAllText(path), new Dictionary<string, byte[]>());
                if (t != null) result.Add(t);
            }
            catch { /* ignore */ }
        }
        return result;
    }

    static Trip? ImportJson(string json, Dictionary<string, byte[]> media)
    {
        Trip? t;
        try { t = JsonSerializer.Deserialize<Trip>(json, Json); }
        catch { return null; }
        if (t == null || string.IsNullOrEmpty(t.Id)) return null;
        if (Load(t.Id) != null) // 撞 id → 存为副本
        {
            t.Id = Guid.NewGuid().ToString("N");
            t.Title += "（导入副本）";
        }
        Save(t);
        if (media.Count > 0)
        {
            var dir = MediaDir(t.Id);
            Directory.CreateDirectory(dir);
            foreach (var d in t.Days)
                foreach (var it in d.Items)
                    foreach (var nb in it.NoteBlocks)
                    {
                        var name = nb.Media;
                        if (string.IsNullOrEmpty(name) || name.Contains('/') || name.Contains("..")) continue;
                        if (media.TryGetValue(name, out var bytes))
                        {
                            try { File.WriteAllBytes(Path.Combine(dir, name), bytes); } catch { /* ignore */ }
                        }
                    }
        }
        return t;
    }

    /// 兼容旧调用：导入单个 JSON 文本
    public static Trip? Import(string json) => ImportJson(json, new Dictionary<string, byte[]>());
}
