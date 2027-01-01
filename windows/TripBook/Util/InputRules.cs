using System.Globalization;
using System.Text.RegularExpressions;
using TripBook.Models;

namespace TripBook.Util;

/// 统一展示格式（各端一致）：金额最多两位小数、去掉尾随 0。
public static class Fmt
{
    public static string Money(double v) => v.ToString("0.##", CultureInfo.InvariantCulture);
}

/// 输入校验（specs/input-validation.md，与 Android Val.kt 同一实现）。
public static class InputRules
{
    static readonly Regex MoneyRe = new(@"^\d{1,6}(\.\d{0,2})?$", RegexOptions.Compiled);
    static readonly Regex DecRe = new(@"^\d{1,6}(\.\d{0,2})?$", RegexOptions.Compiled);

    public static string SanitizeDecimal(string input, int maxInt = 6, int maxFrac = 2)
    {
        var s = input.Replace('。', '.').Replace('，', ',');
        var dot = s.IndexOf('.');
        var intRaw = dot >= 0 ? s[..dot] : s;
        var intPart = new string(intRaw.Where(char.IsDigit).Take(maxInt).ToArray());
        if (dot < 0) return intPart;
        var frac = new string(s[(dot + 1)..].Where(char.IsDigit).Take(maxFrac).ToArray());
        return (intPart.Length == 0 ? "0" : intPart) + "." + frac;
    }

    public static string SanitizeInt(string input, int maxLen = 3) =>
        new(input.Where(char.IsDigit).Take(maxLen).ToArray());

    public static string SanitizeCoord(string input)
    {
        var s = input.Replace('，', ',').Replace('。', '.').Replace('；', ',');
        return new string(s.Where(c => char.IsDigit(c) || c == '.' || c == ',' || c == '-' || c == ' ').Take(40).ToArray());
    }

    public static string SanitizePhone(string input) =>
        new(input.Where(c => char.IsDigit(c) || c == '+' || c == '-' || c == ' ').Take(20).ToArray());

    public static bool ValidMoney(string s)
    {
        s = s.Trim();
        if (s.Length == 0) return true;
        if (!MoneyRe.IsMatch(s)) return false;
        return double.TryParse(s, NumberStyles.Float, CultureInfo.InvariantCulture, out var v) && v <= 999999.99;
    }

    public static bool ValidHeight(string s)
    {
        s = s.Trim();
        if (s.Length == 0) return true;
        return DecRe.IsMatch(s) && double.TryParse(s, NumberStyles.Float, CultureInfo.InvariantCulture, out var v) && v >= 20 && v <= 300;
    }

    public static bool ValidWeight(string s)
    {
        s = s.Trim();
        if (s.Length == 0) return true;
        return DecRe.IsMatch(s) && double.TryParse(s, NumberStyles.Float, CultureInfo.InvariantCulture, out var v) && v >= 1 && v <= 500;
    }

    public static bool ValidAge(string s)
    {
        s = s.Trim();
        if (s.Length == 0) return true;
        return int.TryParse(s, out var v) && v >= 0 && v <= 150;
    }

    public static bool ValidPhone(string s)
    {
        s = s.Trim();
        if (s.Length == 0) return true;
        return s.Length >= 5 && s.Length <= 20 && s.Count(char.IsDigit) >= 5;
    }

    public static double ParseMoney(string s)
    {
        if (!double.TryParse(s.Trim(), NumberStyles.Float, CultureInfo.InvariantCulture, out var v)) return 0;
        return Math.Round(Math.Max(0, v), 2, MidpointRounding.AwayFromZero);
    }

    static int Decimals(string s)
    {
        var i = s.IndexOf('.');
        return i < 0 ? 0 : s.Length - i - 1;
    }

    /// 返回错误文案 key（val.coord / val.coordRange），合法返回 null。
    public static string? CoordErrorKey(string text)
    {
        var t = text.Trim();
        if (t.Length == 0) return null;
        var parts = t.Split(',');
        if (parts.Length != 2) return "val.coord";
        var a = parts[0].Trim();
        var b = parts[1].Trim();
        if (Decimals(a) > 6 || Decimals(b) > 6) return "val.coord";
        if (!double.TryParse(a, NumberStyles.Float, CultureInfo.InvariantCulture, out var lat) ||
            !double.TryParse(b, NumberStyles.Float, CultureInfo.InvariantCulture, out var lng)) return "val.coord";
        if (lat < -90 || lat > 90 || lng < -180 || lng > 180) return "val.coordRange";
        return null;
    }

    public static Coord? ParseCoord(string text)
    {
        if (CoordErrorKey(text) != null) return null;
        var t = text.Trim();
        if (t.Length == 0) return null;
        var parts = t.Split(',');
        var lat = double.Parse(parts[0].Trim(), CultureInfo.InvariantCulture);
        var lng = double.Parse(parts[1].Trim(), CultureInfo.InvariantCulture);
        return new Coord(lat, lng);
    }
}
