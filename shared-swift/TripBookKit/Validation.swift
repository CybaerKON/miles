import Foundation

/// 输入校验（与 Android `Val.kt` / Windows `InputRules.cs` 同源，见 specs/input-validation.md）。
public enum InputRules {
    private static let moneyRe = try! NSRegularExpression(pattern: "^\\d{1,6}(\\.\\d{0,2})?$")
    private static let decRe = try! NSRegularExpression(pattern: "^\\d{1,6}(\\.\\d{0,2})?$")

    private static func matches(_ re: NSRegularExpression, _ s: String) -> Bool {
        re.firstMatch(in: s, range: NSRange(s.startIndex..., in: s)) != nil
    }

    public static func sanitizeDecimal(_ input: String, maxInt: Int = 6, maxFrac: Int = 2) -> String {
        let s = input.replacingOccurrences(of: "。", with: ".").replacingOccurrences(of: "，", with: ",")
        let dot = s.firstIndex(of: ".")
        let intRaw = dot.map { String(s[..<$0]) } ?? s
        let intPart = String(intRaw.filter { $0.isNumber }.prefix(maxInt))
        guard let d = dot else { return intPart }
        let frac = String(s[s.index(after: d)...].filter { $0.isNumber }.prefix(maxFrac))
        return (intPart.isEmpty ? "0" : intPart) + "." + frac
    }

    public static func sanitizeInt(_ input: String, maxLen: Int = 3) -> String {
        String(input.filter { $0.isNumber }.prefix(maxLen))
    }

    public static func sanitizeCoord(_ input: String) -> String {
        let s = input.replacingOccurrences(of: "，", with: ",").replacingOccurrences(of: "。", with: ".").replacingOccurrences(of: "；", with: ",")
        let allowed = s.filter { $0.isNumber || ".,- ".contains($0) }
        return String(allowed.prefix(40))
    }

    public static func sanitizePhone(_ input: String) -> String {
        String(input.filter { $0.isNumber || "+- ".contains($0) }.prefix(20))
    }

    public static func validMoney(_ s: String) -> Bool {
        let t = s.trimmingCharacters(in: .whitespaces)
        if t.isEmpty { return true }
        guard matches(moneyRe, t), let v = Double(t) else { return false }
        return v <= 999999.99
    }

    public static func validHeight(_ s: String) -> Bool {
        let t = s.trimmingCharacters(in: .whitespaces)
        if t.isEmpty { return true }
        guard matches(decRe, t), let v = Double(t) else { return false }
        return (20...300).contains(v)
    }

    public static func validWeight(_ s: String) -> Bool {
        let t = s.trimmingCharacters(in: .whitespaces)
        if t.isEmpty { return true }
        guard matches(decRe, t), let v = Double(t) else { return false }
        return (1...500).contains(v)
    }

    public static func validAge(_ s: String) -> Bool {
        let t = s.trimmingCharacters(in: .whitespaces)
        if t.isEmpty { return true }
        guard let v = Int(t) else { return false }
        return (0...150).contains(v)
    }

    public static func validPhone(_ s: String) -> Bool {
        let t = s.trimmingCharacters(in: .whitespaces)
        if t.isEmpty { return true }
        return (5...20).contains(t.count) && t.filter { $0.isNumber }.count >= 5
    }

    public static func parseMoney(_ s: String) -> Double {
        let v = Double(s.trimmingCharacters(in: .whitespaces)) ?? 0
        return (max(0, v) * 100).rounded() / 100
    }

    /// 返回错误文案 key（val.coord / val.coordRange）；合法返回 nil。
    public static func coordErrorKey(_ text: String) -> String? {
        let t = text.trimmingCharacters(in: .whitespaces)
        if t.isEmpty { return nil }
        let parts = t.split(separator: ",", omittingEmptySubsequences: false).map { $0.trimmingCharacters(in: .whitespaces) }
        guard parts.count == 2 else { return "val.coord" }
        func decimals(_ s: String) -> Int {
            guard let i = s.firstIndex(of: ".") else { return 0 }
            return s.distance(from: s.index(after: i), to: s.endIndex)
        }
        if decimals(parts[0]) > 6 || decimals(parts[1]) > 6 { return "val.coord" }
        guard let lat = Double(parts[0]), let lng = Double(parts[1]) else { return "val.coord" }
        if lat < -90 || lat > 90 || lng < -180 || lng > 180 { return "val.coordRange" }
        return nil
    }

    public static func parseCoord(_ text: String) -> Coord? {
        guard coordErrorKey(text) == nil else { return nil }
        let t = text.trimmingCharacters(in: .whitespaces)
        if t.isEmpty { return nil }
        let parts = t.split(separator: ",").map { String($0).trimmingCharacters(in: .whitespaces) }
        guard parts.count == 2, let lat = Double(parts[0]), let lng = Double(parts[1]) else { return nil }
        return Coord(lat: lat, lng: lng)
    }

    /// 金额展示：最多两位小数并去掉尾随 0
    public static func fmtMoney(_ v: Double) -> String {
        let s = String(format: "%.2f", v)
        var t = s
        while t.hasSuffix("0") { t.removeLast() }
        if t.hasSuffix(".") { t.removeLast() }
        return t.isEmpty ? "0" : t
    }
}
