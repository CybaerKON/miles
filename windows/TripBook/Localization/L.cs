using System.Text.Json;

namespace TripBook.Localization;

public record LangInfo(string Code, string Name, bool BuiltIn);

/// 多语言管理：内置 zh-CN / en，支持导入第三方语言包（specs/i18n.md）。
public static class L
{
    static Dictionary<string, string> _cur = new();
    static Dictionary<string, string> _zh = new();

    public static string Code { get; private set; } = "zh-CN";
    public static List<LangInfo> Available { get; private set; } = new();
    public static event Action? Changed;

    static string AppLangs => Path.Combine(AppContext.BaseDirectory, "langs");
    static string UserLangs => TripBook.Data.TripStore.LangsDir;

    public static void Init()
    {
        Directory.CreateDirectory(UserLangs);
        _zh = LoadStrings(Path.Combine(AppLangs, "zh-CN.json")) ?? new Dictionary<string, string>();
        Available.Clear();
        AddBuiltin("zh-CN");
        if (File.Exists(Path.Combine(AppLangs, "en.json"))) AddBuiltin("en");
        foreach (var f in Directory.GetFiles(UserLangs, "*.json"))
        {
            var (code, name) = Meta(f);
            if (code != null && Available.All(a => a.Code != code)) Available.Add(new LangInfo(code, name ?? code, false));
        }
        var s = TripBook.Data.TripStore.LoadSettings();
        Set(s.TryGetValue("lang", out var v) ? v! : "zh-CN", save: false);
    }

    static void AddBuiltin(string code)
    {
        var (c, n) = Meta(Path.Combine(AppLangs, $"{code}.json"));
        Available.Add(new LangInfo(code, n ?? code, true));
    }

    static (string? code, string? name) Meta(string path)
    {
        try
        {
            using var doc = JsonDocument.Parse(File.ReadAllText(path));
            var m = doc.RootElement.GetProperty("meta");
            return (m.GetProperty("code").GetString(), m.GetProperty("name").GetString());
        }
        catch { return (null, null); }
    }

    static Dictionary<string, string>? LoadStrings(string path)
    {
        try
        {
            using var doc = JsonDocument.Parse(File.ReadAllText(path));
            var o = new Dictionary<string, string>();
            foreach (var p in doc.RootElement.GetProperty("strings").EnumerateObject())
                o[p.Name] = p.Value.GetString() ?? "";
            return o;
        }
        catch { return null; }
    }

    public static string T(string key) =>
        _cur.TryGetValue(key, out var v) ? v :
        _zh.TryGetValue(key, out var z) ? z : key;

    public static void Set(string code, bool save = true)
    {
        var path = code == "zh-CN" ? Path.Combine(AppLangs, "zh-CN.json")
                 : code == "en" ? Path.Combine(AppLangs, "en.json")
                 : Path.Combine(UserLangs, $"{code}.json");
        _cur = LoadStrings(path) ?? new Dictionary<string, string>();
        Code = code;
        if (save)
        {
            var s = TripBook.Data.TripStore.LoadSettings();
            s["lang"] = code;
            TripBook.Data.TripStore.SaveSettings(s);
        }
        Changed?.Invoke();
    }

    /// 导入语言包：校验 format==1 且 strings 非空；成功返回语言 code。
    public static bool ImportPack(string srcPath, out string code, out string error)
    {
        code = ""; error = "";
        try
        {
            using var doc = JsonDocument.Parse(File.ReadAllText(srcPath));
            var root = doc.RootElement;
            if (!root.TryGetProperty("meta", out var meta) || !root.TryGetProperty("strings", out var st))
            { error = "缺少 meta 或 strings 节"; return false; }
            if (meta.TryGetProperty("format", out var f) && f.GetInt32() != 1)
            { error = "format 版本不受支持"; return false; }
            if (st.EnumerateObject().FirstOrDefault().Value.ValueKind == JsonValueKind.Undefined)
            { error = "strings 为空"; return false; }
            code = meta.GetProperty("code").GetString()!;
            var name = meta.GetProperty("name").GetString() ?? code;
            var dest = Path.Combine(UserLangs, $"{code}.json");
            File.Copy(srcPath, dest, overwrite: true);
            var codeLocal = code;
            if (Available.All(a => a.Code != codeLocal)) Available.Add(new LangInfo(codeLocal, name, false));
            return true;
        }
        catch (Exception ex) { error = ex.Message; return false; }
    }

    public static void RemovePack(string code)
    {
        if (code is "zh-CN" or "en") return;
        var f = Path.Combine(UserLangs, $"{code}.json");
        if (File.Exists(f)) File.Delete(f);
        Available.RemoveAll(a => a.Code == code);
        if (Code == code) Set("zh-CN");
    }
}
