package com.kam3ikaze.electronics.core

import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong

/** لون نطاق على المقاومة. */
data class BandColor(val name: String, val argb: Long)

object ResistorCode {
    val black = BandColor("أسود", 0xFF111111)
    val brown = BandColor("بني", 0xFF7B3F00)
    val red = BandColor("أحمر", 0xFFE53935)
    val orange = BandColor("برتقالي", 0xFFFB8C00)
    val yellow = BandColor("أصفر", 0xFFFDD835)
    val green = BandColor("أخضر", 0xFF43A047)
    val blue = BandColor("أزرق", 0xFF1E88E5)
    val violet = BandColor("بنفسجي", 0xFF8E24AA)
    val grey = BandColor("رمادي", 0xFF9E9E9E)
    val white = BandColor("أبيض", 0xFFF5F5F5)
    val gold = BandColor("ذهبي", 0xFFD4AF37)
    val silver = BandColor("فضي", 0xFFC0C0C0)
    val none = BandColor("بلا لون", 0xFFD9B77E)

    /** ألوان الأرقام 0..9 */
    val digits = listOf(black, brown, red, orange, yellow, green, blue, violet, grey, white)

    /** المضاعفات: الأس -2..9 */
    val multiplierExps: List<Int> = (-2..9).toList()
    fun multiplierColor(exp: Int): BandColor = when (exp) {
        -2 -> silver
        -1 -> gold
        else -> digits[exp]
    }

    /** التسامح: اللون ← النسبة المئوية */
    val tolerances: List<Pair<BandColor, Double>> = listOf(
        brown to 1.0, red to 2.0, green to 0.5, blue to 0.25, violet to 0.1, grey to 0.05,
        gold to 5.0, silver to 10.0, none to 20.0,
    )

    /** المعامل الحراري ppm/°C (النطاق السادس) */
    val tempCos: List<Pair<BandColor, Int>> = listOf(
        black to 250, brown to 100, red to 50, orange to 15, yellow to 25, blue to 10, violet to 5,
    )

    /** القيمة (أوم) من الأرقام والأس. */
    fun value(digitList: List<Int>, exp: Int): Double {
        var n = 0L
        for (d in digitList) n = n * 10 + d
        return n * 10.0.pow(exp)
    }

    /** يحوّل قيمة إلى (أرقام، أس) بعدد أرقام معنوية n (2 أو 3). null إن كانت خارج المدى. */
    fun bandsFor(value: Double, n: Int): Pair<List<Int>, Int>? {
        if (value.isNaN() || value < 0) return null
        if (value == 0.0) return List(n) { 0 } to 0
        var exp = floor(log10(value)).toInt() - (n - 1)
        var mant = (value / 10.0.pow(exp)).roundToLong()
        if (mant >= 10.0.pow(n).toLong()) {
            mant /= 10
            exp += 1
        }
        if (exp < -2) {
            // قيم صغيرة جداً: نقرّب إلى أقرب ما يمكن تمثيله بالفضي
            return null
        }
        if (exp > 9) return null
        val ds = ArrayList<Int>()
        var m = mant
        repeat(n) {
            ds.add(0, (m % 10).toInt())
            m /= 10
        }
        return ds to exp
    }
}
