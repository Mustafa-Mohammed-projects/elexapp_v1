package com.kam3ikaze.electronics.core

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** يكتب القيمة بالبادئة الهندسية المناسبة: 4700 Ω → "4.7 kΩ". */
fun fmt(v: Double, unit: String = "", sig: Int = 3): String {
    if (v.isNaN()) return "—"
    if (v.isInfinite()) return (if (v > 0) "∞ " else "-∞ ") + unit
    if (v == 0.0) return "0 $unit".trim()
    val a = abs(v)
    val prefixes = listOf("p", "n", "µ", "m", "", "k", "M", "G")
    var idx = floor(log10(a) / 3).toInt() + 4
    idx = idx.coerceIn(0, prefixes.size - 1)
    val scaled = v / 1000.0.pow(idx - 4)
    return (trimNum(scaled, sig) + " " + prefixes[idx] + unit).trim()
}

/** رقم بعدد أرقام معنوية محدد دون أصفار زائدة. */
fun trimNum(x: Double, sig: Int = 3): String {
    if (x == 0.0) return "0"
    val digitsBefore = floor(log10(abs(x))).toInt() + 1
    val decimals = (sig - digitsBefore).coerceIn(0, 8)
    var s = String.format(Locale.US, "%." + decimals + "f", x)
    if (s.contains('.')) s = s.trimEnd('0').trimEnd('.')
    return s
}

/** تحليل نص مثل 4.7k أو 4k7 أو 2.2M أو 470 أو 0R47 إلى رقم. يُرجع null عند الفشل. */
fun parseEng(text: String): Double? {
    var s = text.trim().replace("Ω", "").replace("ohm", "", true).replace(" ", "").replace(",", ".")
    if (s.isEmpty()) return null
    val letters = "rRkKmMuU"
    val pos = s.indexOfFirst { it in letters }
    if (pos >= 0) {
        val ch = s[pos]
        val before = s.substring(0, pos)
        val after = s.substring(pos + 1)
        if (after.any { !it.isDigit() } || before.any { !it.isDigit() && it != '.' }) return null
        val mult = when (ch.lowercaseChar()) {
            'k' -> 1e3
            'm' -> 1e6
            'u' -> 1e-6
            else -> 1.0
        }
        val number = (if (before.isEmpty()) "0" else before) + (if (after.isNotEmpty()) ".$after" else "")
        return number.toDoubleOrNull()?.times(mult)
    }
    return s.toDoubleOrNull()
}
