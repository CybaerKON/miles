package com.tripbook.app.util

import com.tripbook.app.data.model.Coord
import java.util.Locale

/**
 * 输入校验与格式化（各端一致，规则见 specs/input-validation.md）。
 * 金额/身高/体重：小数最多 2 位；年龄：整数；坐标：最多 6 位小数、范围校验；电话：数字 + + - 空格。
 */
object Val {
    private val MONEY_RE = Regex("^\\d{1,6}(\\.\\d{0,2})?$")
    private val DEC_RE = Regex("^\\d{1,6}(\\.\\d{0,2})?$")

    /** 输入时净化小数：只留数字与第一个点，整数位 ≤ maxInt，小数位 ≤ maxFrac；全角标点转半角 */
    fun sanitizeDecimal(input: String, maxInt: Int = 6, maxFrac: Int = 2): String {
        val s = input.replace('。', '.').replace('，', ',')
        val dot = s.indexOf('.')
        val intPart = (if (dot >= 0) s.substring(0, dot) else s).filter { it.isDigit() }.take(maxInt)
        if (dot < 0) return intPart
        val frac = s.substring(dot + 1).filter { it.isDigit() }.take(maxFrac)
        return (intPart.ifEmpty { "0" }) + "." + frac
    }

    fun sanitizeInt(input: String, maxLen: Int = 3): String = input.filter { it.isDigit() }.take(maxLen)

    fun sanitizeCoord(input: String): String {
        val s = input.replace('，', ',').replace('。', '.').replace('；', ',')
        return s.filter { it.isDigit() || it == '.' || it == ',' || it == '-' || it == ' ' }.take(40)
    }

    fun sanitizePhone(input: String): String =
        input.filter { it.isDigit() || it == '+' || it == '-' || it == ' ' }.take(20)

    fun validMoney(s: String): Boolean {
        val t = s.trim()
        if (t.isEmpty()) return true
        if (!MONEY_RE.matches(t)) return false
        return (t.toDoubleOrNull() ?: Double.MAX_VALUE) <= 999999.99
    }

    fun validHeight(s: String): Boolean {
        val t = s.trim(); if (t.isEmpty()) return true
        if (!DEC_RE.matches(t)) return false
        val v = t.toDoubleOrNull() ?: return false
        return v in 20.0..300.0
    }

    fun validWeight(s: String): Boolean {
        val t = s.trim(); if (t.isEmpty()) return true
        if (!DEC_RE.matches(t)) return false
        val v = t.toDoubleOrNull() ?: return false
        return v in 1.0..500.0
    }

    fun validAge(s: String): Boolean {
        val t = s.trim(); if (t.isEmpty()) return true
        val v = t.toIntOrNull() ?: return false
        return v in 0..150
    }

    fun validPhone(s: String): Boolean {
        val t = s.trim(); if (t.isEmpty()) return true
        if (t.length !in 5..20) return false
        return t.count { it.isDigit() } >= 5
    }

    fun parseMoney(s: String): Double {
        val v = s.trim().toDoubleOrNull() ?: 0.0
        return round2(v.coerceAtLeast(0.0))
    }

    fun round2(v: Double): Double = Math.round(v * 100.0) / 100.0

    /** 坐标解析：空串返回 null；格式错/超范围均返回 null（用 coordErrorKey 区分文案） */
    fun parseCoord(text: String): Coord? {
        val t = text.trim()
        if (t.isEmpty()) return null
        val parts = t.split(',')
        if (parts.size != 2) return null
        val a = parts[0].trim(); val b = parts[1].trim()
        if (decimals(a) > 6 || decimals(b) > 6) return null
        val lat = a.toDoubleOrNull() ?: return null
        val lng = b.toDoubleOrNull() ?: return null
        if (lat < -90.0 || lat > 90.0 || lng < -180.0 || lng > 180.0) return null
        return Coord(lat, lng)
    }

    /** 返回错误文案的 i18n key；合法返回 null */
    fun coordErrorKey(text: String): String? {
        val t = text.trim()
        if (t.isEmpty()) return null
        val parts = t.split(',')
        if (parts.size != 2) return "val.coord"
        val a = parts[0].trim(); val b = parts[1].trim()
        if (decimals(a) > 6 || decimals(b) > 6) return "val.coord"
        val lat = a.toDoubleOrNull() ?: return "val.coord"
        val lng = b.toDoubleOrNull() ?: return "val.coord"
        if (lat < -90.0 || lat > 90.0 || lng < -180.0 || lng > 180.0) return "val.coordRange"
        return null
    }

    private fun decimals(s: String): Int {
        val i = s.indexOf('.')
        return if (i < 0) 0 else s.length - i - 1
    }

    /** 金额展示：最多两位小数、去掉尾随 0（140.00 → 140，12.50 → 12.5） */
    fun fmtMoney(v: Double): String {
        val s = String.format(Locale.US, "%.2f", v)
        return s.trimEnd('0').trimEnd('.').ifEmpty { "0" }
    }
}
