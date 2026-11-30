package com.kam3ikaze.electronics.core

import kotlin.math.abs
import kotlin.math.max

/** نقطة على شبكة اللوحة. */
data class GridPt(val x: Int, val y: Int)

enum class PartType(
    val label: String,
    val unit: String,
    val defaultValue: Double,
    val min: Double,
    val max: Double,
) {
    WIRE("سلك", "", 0.0, 0.0, 0.0),
    BATTERY("بطارية", "V", 9.0, 1.0, 24.0),
    RESISTOR("مقاومة", "Ω", 330.0, 1.0, 1e6),
    LED("LED", "V", 2.0, 1.6, 3.4),       // القيمة = جهد التوصيل Vf
    DIODE("دايود", "V", 0.7, 0.3, 1.0),   // القيمة = جهد التوصيل Vf
    BULB("مصباح", "Ω", 100.0, 5.0, 1000.0),
    SWITCH("مفتاح", "", 0.0, 0.0, 0.0),
}

/** عنصر موصول بين نقطتين: a هو الطرف الموجب/الأنود. */
data class Part(
    val id: Int,
    val type: PartType,
    val a: GridPt,
    val b: GridPt,
    val value: Double = type.defaultValue,
    val closed: Boolean = true,
)

class CircuitResult(
    val message: String?,                       // سبب عدم إمكان الحل
    val voltage: Map<Int, Double>,              // فرق الجهد على العنصر (Va − Vb)
    val current: Map<Int, Double>,              // التيار من a إلى b عبر العنصر (للبطارية: التيار المُسلَّم للدائرة من + إلى الخارج)
    val warnings: List<String>,
    val conducting: Set<Int>,                   // الدايودات/LED الموصِّلة
)

object CircuitSolver {
    private const val GMIN = 1e-9
    private const val R_SWITCH = 1e-3
    private const val R_WIRE_SHORT = 1e-3
    private const val RD_DIODE = 2.0

    private class UF {
        val p = HashMap<GridPt, GridPt>()
        fun find(x: GridPt): GridPt {
            var r = x
            while (true) {
                val q = p[r] ?: break
                if (q == r) break
                r = q
            }
            // ضغط المسار
            var c = x
            while (c != r) {
                val n = p[c] ?: r
                p[c] = r
                c = n
            }
            p.putIfAbsent(r, r)
            return r
        }
        fun union(a: GridPt, b: GridPt) {
            val ra = find(a)
            val rb = find(b)
            if (ra != rb) p[ra] = rb
        }
    }

    fun solve(parts: List<Part>): CircuitResult {
        val empty = CircuitResult(null, emptyMap(), emptyMap(), emptyList(), emptySet())
        val batteries = parts.filter { it.type == PartType.BATTERY }
        if (batteries.isEmpty()) return CircuitResult("أضف بطارية للبدء.", emptyMap(), emptyMap(), emptyList(), emptySet())

        val uf = UF()
        for (p in parts) {
            uf.find(p.a); uf.find(p.b)
            if (p.type == PartType.WIRE) uf.union(p.a, p.b)
        }
        val elems = parts.filter { it.type != PartType.WIRE }
        if (elems.isEmpty()) return empty

        // ترقيم العقد
        val nodeIndex = HashMap<GridPt, Int>()
        for (p in elems) {
            for (pt in listOf(p.a, p.b)) {
                val r = uf.find(pt)
                if (r !in nodeIndex) nodeIndex[r] = nodeIndex.size
            }
        }
        val warnings = ArrayList<String>()

        // عقدة المرجع: الطرف السالب لأول بطارية
        val refNode = nodeIndex[uf.find(batteries.first().b)]!!
        val n = nodeIndex.size
        // بطاريات صالحة (طرفاها في عقدتين مختلفتين)
        val goodBatt = ArrayList<Part>()
        val shorted = HashSet<Int>()
        for (b in batteries) {
            if (uf.find(b.a) == uf.find(b.b)) {
                shorted.add(b.id)
                warnings.add("قصر دائرة مباشر على البطارية! افصل السلك الذي يصل قطبيها.")
            } else goodBatt.add(b)
        }

        val diodes = elems.filter { it.type == PartType.LED || it.type == PartType.DIODE }
        val on = HashMap<Int, Boolean>()
        for (d in diodes) on[d.id] = false

        var x = DoubleArray(0)
        var iter = 0
        val size = n + goodBatt.size
        while (true) {
            val a = Array(size) { DoubleArray(size) }
            val z = DoubleArray(size)

            fun node(pt: GridPt) = nodeIndex[uf.find(pt)]!!
            fun stampG(i: Int, j: Int, g: Double) {
                a[i][i] += g; a[j][j] += g; a[i][j] -= g; a[j][i] -= g
            }
            for (i in 0 until n) a[i][i] += GMIN

            for (p in elems) {
                val i = node(p.a)
                val j = node(p.b)
                when (p.type) {
                    PartType.RESISTOR -> stampG(i, j, 1.0 / max(p.value, 1e-3))
                    PartType.BULB -> stampG(i, j, 1.0 / max(p.value, 1e-3))
                    PartType.SWITCH -> stampG(i, j, if (p.closed) 1.0 / R_SWITCH else GMIN)
                    PartType.LED, PartType.DIODE -> {
                        if (on[p.id] == true) {
                            val g = 1.0 / RD_DIODE
                            stampG(i, j, g)
                            z[i] += g * p.value
                            z[j] -= g * p.value
                        } else stampG(i, j, GMIN)
                    }
                    else -> {}
                }
            }
            // مصادر الجهد: المجهول k هو التيار من العقدة a (+) عبر المصدر إلى b (−)
            goodBatt.forEachIndexed { k, b ->
                val i = node(b.a)
                val j = node(b.b)
                val row = n + k
                a[i][row] += 1.0
                a[j][row] -= 1.0
                a[row][i] += 1.0
                a[row][j] -= 1.0
                z[row] = b.value
            }
            // نثبّت جهد المرجع بصفر: نستبدل معادلة عقدة المرجع
            for (c in 0 until size) a[refNode][c] = 0.0
            a[refNode][refNode] = 1.0
            z[refNode] = 0.0

            val sol = gauss(a, z) ?: return CircuitResult(
                "تعذّر حل الدائرة (تأكد من اكتمال الحلقة).", emptyMap(), emptyMap(), warnings, emptySet())
            x = sol

            // تحقق من حالة الدايودات
            var changed = false
            for (d in diodes) {
                val vd = x[node(d.a)] - x[node(d.b)]
                val cur = if (on[d.id] == true) (vd - d.value) / RD_DIODE else 0.0
                if (on[d.id] == true && cur < 0) { on[d.id] = false; changed = true }
                else if (on[d.id] == false && vd > d.value) { on[d.id] = true; changed = true }
            }
            iter++
            if (!changed || iter > 40) break
        }

        fun nv(pt: GridPt): Double = x[nodeIndex[uf.find(pt)]!!]
        val volt = HashMap<Int, Double>()
        val cur = HashMap<Int, Double>()
        val conducting = HashSet<Int>()
        for (p in elems) {
            val vd = nv(p.a) - nv(p.b)
            volt[p.id] = vd
            cur[p.id] = when (p.type) {
                PartType.RESISTOR, PartType.BULB -> vd / max(p.value, 1e-3)
                PartType.SWITCH -> if (p.closed) vd / R_SWITCH else 0.0
                PartType.LED, PartType.DIODE -> if (on[p.id] == true) {
                    conducting.add(p.id); (vd - p.value) / RD_DIODE
                } else 0.0
                PartType.BATTERY -> {
                    val k = goodBatt.indexOfFirst { it.id == p.id }
                    // x[n+k] هو التيار الداخل إلى + عبر المصدر؛ المُسلَّم للدائرة = −x
                    if (k >= 0) -x[n + k] else 0.0
                }
                else -> 0.0
            }
        }

        // تحذيرات
        for (p in elems) {
            val i = abs(cur[p.id] ?: 0.0)
            when (p.type) {
                PartType.LED -> if (i > 0.030) warnings.add("LED يمر به ${fmt(i, "A")} — أكثر من الحد الآمن (≈ 20 mA) وسيحترق. أضف مقاومة تحدّ التيار.")
                PartType.RESISTOR -> {
                    val w = i * i * p.value
                    if (w > 0.25) warnings.add("مقاومة ${fmt(p.value, "Ω")} تبدّد ${fmt(w, "W")} — أكبر من ¼ واط وستسخن.")
                }
                PartType.BATTERY -> if (p.id !in shorted && i > 1.0) warnings.add("البطارية تُسحب منها ${fmt(i, "A")} — حمل ثقيل جداً.")
                else -> {}
            }
        }
        if (diodes.any { it.type == PartType.LED && abs(cur[it.id] ?: 0.0) in 1e-9..0.0005 } && warnings.isEmpty()) {
            // LED شبه مطفأ: لا تحذير، فقط معلومة تظهر في الواجهة
        }
        return CircuitResult(null, volt, cur, warnings.distinct(), conducting)
    }

    /** حل نظام خطي بالحذف الغاوسي مع محورة جزئية. */
    fun gauss(a: Array<DoubleArray>, b: DoubleArray): DoubleArray? {
        val n = b.size
        val m = Array(n) { r -> DoubleArray(n + 1) { c -> if (c < n) a[r][c] else b[r] } }
        for (col in 0 until n) {
            var piv = col
            for (r in col + 1 until n) if (abs(m[r][col]) > abs(m[piv][col])) piv = r
            if (abs(m[piv][col]) < 1e-14) return null
            val t = m[piv]; m[piv] = m[col]; m[col] = t
            for (r in col + 1 until n) {
                val f = m[r][col] / m[col][col]
                if (f == 0.0) continue
                for (c in col..n) m[r][c] -= f * m[col][c]
            }
        }
        val x = DoubleArray(n)
        for (r in n - 1 downTo 0) {
            var s = m[r][n]
            for (c in r + 1 until n) s -= m[r][c] * x[c]
            x[r] = s / m[r][r]
        }
        return x
    }

    /** تسلسل نصي للحفظ: type,ax,ay,bx,by,value,closed لكل سطر. */
    fun serialize(parts: List<Part>): String = parts.joinToString("\n") {
        "${it.type.name},${it.a.x},${it.a.y},${it.b.x},${it.b.y},${it.value},${if (it.closed) 1 else 0}"
    }

    fun deserialize(text: String): List<Part> {
        var id = 1
        val out = ArrayList<Part>()
        for (line in text.lines()) {
            val f = line.split(",")
            if (f.size < 7) continue
            val t = runCatching { PartType.valueOf(f[0]) }.getOrNull() ?: continue
            val nums = f.drop(1).map { it.toDoubleOrNull() }
            if (nums.any { it == null }) continue
            out.add(Part(id++, t, GridPt(nums[0]!!.toInt(), nums[1]!!.toInt()),
                GridPt(nums[2]!!.toInt(), nums[3]!!.toInt()), nums[4]!!, nums[5]!! > 0.5))
        }
        return out
    }
}
