package com.kam3ikaze.electronics.core

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

enum class Layer(val label: String) { TOP("علوية"), BOTTOM("سفلية") }

/** قاعدة بصمة: مواضع الأقطاب بالنسبة لنقطة الإدراج، بوحدات الشبكة (1 وحدة = 2.54 ملم). */
enum class Footprint(val label: String, val prefix: String, val pads: List<Pair<Int, Int>>) {
    PAD("قطب", "P", listOf(0 to 0)),
    RES("مقاومة", "R", listOf(0 to 0, 4 to 0)),
    LED("LED", "D", listOf(0 to 0, 2 to 0)),
    CAP("مكثف", "C", listOf(0 to 0, 2 to 0)),
    HEADER2("وصلة ×2", "J", listOf(0 to 0, 0 to 1)),
    HEADER4("وصلة ×4", "J", listOf(0 to 0, 0 to 1, 0 to 2, 0 to 3)),
    TRANSISTOR("ترانزيستور", "Q", listOf(0 to 0, 1 to 0, 2 to 0)),
    DIP8("DIP-8", "U", listOf(0 to 0, 0 to 1, 0 to 2, 0 to 3, 3 to 3, 3 to 2, 3 to 1, 3 to 0)),
}

data class Pad(val id: Int, val x: Int, val y: Int, val ref: String)
data class Trace(val id: Int, val layer: Layer, val x1: Int, val y1: Int, val x2: Int, val y2: Int, val widthMil: Int)
data class Via(val id: Int, val x: Int, val y: Int)

data class Board(
    val cols: Int = 30,
    val rows: Int = 20,
    val pads: List<Pad> = emptyList(),
    val traces: List<Trace> = emptyList(),
    val vias: List<Via> = emptyList(),
    val nextId: Int = 1,
    val counters: Map<String, Int> = emptyMap(),
)

object PcbModel {
    const val UNIT_MM = 2.54

    fun placeFootprint(b: Board, fp: Footprint, x: Int, y: Int, rotated: Boolean = false): Board {
        // يرفض الوضع خارج اللوحة أو فوق قطب قائم
        val pts = fp.pads.map { (dx, dy) -> if (rotated) x + dy to y + dx else x + dx to y + dy }
        if (pts.any { (px, py) -> px < 0 || py < 0 || px >= b.cols || py >= b.rows }) return b
        if (pts.any { (px, py) -> b.pads.any { it.x == px && it.y == py } }) return b
        val n = (b.counters[fp.prefix] ?: 0) + 1
        var id = b.nextId
        val newPads = pts.mapIndexed { i, (px, py) ->
            Pad(id++, px, py, if (fp.pads.size == 1) "${fp.prefix}$n" else "${fp.prefix}$n.${i + 1}")
        }
        return b.copy(pads = b.pads + newPads, nextId = id, counters = b.counters + (fp.prefix to n))
    }

    /** يوزّع المسار إلى قطعتين بزاوية 0/45/90 فقط: قطعة قطرية ثم مستقيمة. */
    fun routeSegments(x1: Int, y1: Int, x2: Int, y2: Int): List<Pair<Pair<Int, Int>, Pair<Int, Int>>> {
        val dx = x2 - x1
        val dy = y2 - y1
        if (dx == 0 && dy == 0) return emptyList()
        if (dx == 0 || dy == 0 || abs(dx) == abs(dy)) return listOf((x1 to y1) to (x2 to y2))
        val d = min(abs(dx), abs(dy))
        val mx = x1 + d * Integer.signum(dx)
        val my = y1 + d * Integer.signum(dy)
        return listOf((x1 to y1) to (mx to my), (mx to my) to (x2 to y2))
    }

    fun addTrace(b: Board, layer: Layer, x1: Int, y1: Int, x2: Int, y2: Int, widthMil: Int = 12): Board {
        var id = b.nextId
        val segs = routeSegments(x1, y1, x2, y2).map { (p, q) ->
            Trace(id++, layer, p.first, p.second, q.first, q.second, widthMil)
        }
        if (segs.isEmpty()) return b
        return b.copy(traces = b.traces + segs, nextId = id)
    }

    fun addVia(b: Board, x: Int, y: Int): Board {
        if (b.vias.any { it.x == x && it.y == y }) return b
        return b.copy(vias = b.vias + Via(b.nextId, x, y), nextId = b.nextId + 1)
    }

    /** يحذف أقرب عنصر قرب نقطة (بوحدات الشبكة، كسرية). أولوية: فيا ← أثر ← قطب. */
    fun deleteAt(b: Board, gx: Double, gy: Double, layer: Layer): Board {
        val tol = 0.45
        b.vias.firstOrNull { hypot(it.x - gx, it.y - gy) < tol }?.let { v ->
            return b.copy(vias = b.vias - v)
        }
        var best: Trace? = null
        var bestD = tol
        for (t in b.traces) {
            if (t.layer != layer) continue
            val d = distPointSeg(gx, gy, t.x1.toDouble(), t.y1.toDouble(), t.x2.toDouble(), t.y2.toDouble())
            if (d < bestD) { bestD = d; best = t }
        }
        if (best != null) return b.copy(traces = b.traces - best)
        b.pads.firstOrNull { hypot(it.x - gx, it.y - gy) < tol }?.let { p ->
            return b.copy(pads = b.pads - p)
        }
        return b
    }

    fun distPointSeg(px: Double, py: Double, x1: Double, y1: Double, x2: Double, y2: Double): Double {
        val dx = x2 - x1
        val dy = y2 - y1
        val l2 = dx * dx + dy * dy
        if (l2 == 0.0) return hypot(px - x1, py - y1)
        val t = (((px - x1) * dx + (py - y1) * dy) / l2).coerceIn(0.0, 1.0)
        return hypot(px - (x1 + t * dx), py - (y1 + t * dy))
    }

    // ---------- الاتصال الكهربائي ----------
    private data class Node(val x: Int, val y: Int, val layer: Layer)

    private class UF {
        val p = HashMap<Node, Node>()
        fun find(a: Node): Node {
            var r = a
            while (true) {
                val q = p[r] ?: break
                if (q == r) break
                r = q
            }
            p.putIfAbsent(r, r)
            return r
        }
        fun union(a: Node, b: Node) {
            val ra = find(a); val rb = find(b)
            if (ra != rb) p[ra] = rb
        }
    }

    /** يبني مكوّنات الاتصال: كل قطب يصل الطبقتين، وكذلك الفيا. */
    private fun connectivity(b: Board): UF {
        val uf = UF()
        for (t in b.traces) uf.union(Node(t.x1, t.y1, t.layer), Node(t.x2, t.y2, t.layer))
        for (p in b.pads) uf.union(Node(p.x, p.y, Layer.TOP), Node(p.x, p.y, Layer.BOTTOM))
        for (v in b.vias) uf.union(Node(v.x, v.y, Layer.TOP), Node(v.x, v.y, Layer.BOTTOM))
        return uf
    }

    /** عدد الشبكات (مكوّنات متصلة تحوي أقطاباً) وأي أقطاب غير موصولة. */
    data class Report(val errors: List<String>, val warnings: List<String>, val netCount: Int)

    fun check(b: Board): Report {
        val errors = ArrayList<String>()
        val warnings = ArrayList<String>()
        val uf = connectivity(b)

        // أقطاب بلا أي أثر أو فيا
        for (p in b.pads) {
            val touched = b.traces.any { (it.x1 == p.x && it.y1 == p.y) || (it.x2 == p.x && it.y2 == p.y) } ||
                b.vias.any { it.x == p.x && it.y == p.y }
            if (!touched) warnings.add("القطب ${p.ref} غير موصول بأي أثر.")
        }

        // تقاطع آثار على نفس الطبقة من شبكتين مختلفتين
        val ts = b.traces
        for (i in ts.indices) for (j in i + 1 until ts.size) {
            val a = ts[i]; val c = ts[j]
            if (a.layer != c.layer) continue
            val na = uf.find(Node(a.x1, a.y1, a.layer))
            val nc = uf.find(Node(c.x1, c.y1, c.layer))
            if (na == nc) continue
            val minGap = (a.widthMil + c.widthMil) / 2.0 / 100.0 / 1.0 // بوحدة 0.1 بوصة (= وحدة شبكة)
            val d = segSegDist(a, c)
            if (d < minGap) {
                errors.add("تداخل بين أثرين مختلفين على الطبقة ${a.layer.label} قرب (${a.x1},${a.y1}) و(${c.x1},${c.y1}).")
            }
        }

        // أثر يمر فوق قطب لشبكة أخرى
        for (t in ts) {
            val tn = uf.find(Node(t.x1, t.y1, t.layer))
            for (p in b.pads) {
                val pn = uf.find(Node(p.x, p.y, t.layer))
                if (pn == tn) continue
                val d = distPointSeg(p.x.toDouble(), p.y.toDouble(), t.x1.toDouble(), t.y1.toDouble(), t.x2.toDouble(), t.y2.toDouble())
                if (d < 0.3 + t.widthMil / 200.0) {
                    errors.add("الأثر قرب (${t.x1},${t.y1}) يلمس القطب ${p.ref} من شبكة أخرى.")
                }
            }
        }

        // فيا بلا آثار على إحدى الطبقتين
        for (v in b.vias) {
            val top = b.traces.any { it.layer == Layer.TOP && ((it.x1 == v.x && it.y1 == v.y) || (it.x2 == v.x && it.y2 == v.y)) }
            val bot = b.traces.any { it.layer == Layer.BOTTOM && ((it.x1 == v.x && it.y1 == v.y) || (it.x2 == v.x && it.y2 == v.y)) }
            if (!(top && bot)) warnings.add("فيا عند (${v.x},${v.y}) لا تصل أثرين على الطبقتين.")
        }

        // عدد الشبكات: مكوّنات تحوي قطباً واحداً على الأقل ومعها أكثر من قطب
        val groups = HashMap<Node, Int>()
        for (p in b.pads) {
            val r = uf.find(Node(p.x, p.y, Layer.TOP))
            groups[r] = (groups[r] ?: 0) + 1
        }
        val nets = groups.values.count { it >= 2 }
        if (b.pads.isEmpty()) warnings.add("لا توجد مكوّنات على اللوحة بعد.")
        return Report(errors.distinct(), warnings, nets)
    }

    private fun segSegDist(a: Trace, c: Trace): Double {
        // تقاطع حقيقي → 0
        if (segmentsIntersect(a, c)) return 0.0
        val d1 = distPointSeg(a.x1.toDouble(), a.y1.toDouble(), c.x1.toDouble(), c.y1.toDouble(), c.x2.toDouble(), c.y2.toDouble())
        val d2 = distPointSeg(a.x2.toDouble(), a.y2.toDouble(), c.x1.toDouble(), c.y1.toDouble(), c.x2.toDouble(), c.y2.toDouble())
        val d3 = distPointSeg(c.x1.toDouble(), c.y1.toDouble(), a.x1.toDouble(), a.y1.toDouble(), a.x2.toDouble(), a.y2.toDouble())
        val d4 = distPointSeg(c.x2.toDouble(), c.y2.toDouble(), a.x1.toDouble(), a.y1.toDouble(), a.x2.toDouble(), a.y2.toDouble())
        return min(min(d1, d2), min(d3, d4))
    }

    private fun cross(ax: Int, ay: Int, bx: Int, by: Int, cx: Int, cy: Int): Int =
        (bx - ax) * (cy - ay) - (by - ay) * (cx - ax)

    private fun onSeg(ax: Int, ay: Int, bx: Int, by: Int, px: Int, py: Int) =
        px >= min(ax, bx) && px <= max(ax, bx) && py >= min(ay, by) && py <= max(ay, by)

    private fun segmentsIntersect(a: Trace, c: Trace): Boolean {
        val d1 = Integer.signum(cross(c.x1, c.y1, c.x2, c.y2, a.x1, a.y1))
        val d2 = Integer.signum(cross(c.x1, c.y1, c.x2, c.y2, a.x2, a.y2))
        val d3 = Integer.signum(cross(a.x1, a.y1, a.x2, a.y2, c.x1, c.y1))
        val d4 = Integer.signum(cross(a.x1, a.y1, a.x2, a.y2, c.x2, c.y2))
        if (d1 * d2 < 0 && d3 * d4 < 0) return true
        if (d1 == 0 && onSeg(c.x1, c.y1, c.x2, c.y2, a.x1, a.y1)) return true
        if (d2 == 0 && onSeg(c.x1, c.y1, c.x2, c.y2, a.x2, a.y2)) return true
        if (d3 == 0 && onSeg(a.x1, a.y1, a.x2, a.y2, c.x1, c.y1)) return true
        if (d4 == 0 && onSeg(a.x1, a.y1, a.x2, a.y2, c.x2, c.y2)) return true
        return false
    }

    // ---------- الحفظ ----------
    fun serialize(b: Board): String {
        val sb = StringBuilder()
        sb.append("B,${b.cols},${b.rows},${b.nextId}\n")
        for ((k, v) in b.counters) sb.append("C,$k,$v\n")
        for (p in b.pads) sb.append("P,${p.id},${p.x},${p.y},${p.ref}\n")
        for (t in b.traces) sb.append("T,${t.id},${t.layer.name},${t.x1},${t.y1},${t.x2},${t.y2},${t.widthMil}\n")
        for (v in b.vias) sb.append("V,${v.id},${v.x},${v.y}\n")
        return sb.toString()
    }

    fun deserialize(text: String): Board {
        var b = Board()
        val pads = ArrayList<Pad>(); val traces = ArrayList<Trace>(); val vias = ArrayList<Via>()
        val counters = HashMap<String, Int>()
        for (line in text.lines()) {
            val f = line.split(",")
            try {
                when (f[0]) {
                    "B" -> b = b.copy(cols = f[1].toInt(), rows = f[2].toInt(), nextId = f[3].toInt())
                    "C" -> counters[f[1]] = f[2].toInt()
                    "P" -> pads.add(Pad(f[1].toInt(), f[2].toInt(), f[3].toInt(), f[4]))
                    "T" -> traces.add(Trace(f[1].toInt(), Layer.valueOf(f[2]), f[3].toInt(), f[4].toInt(), f[5].toInt(), f[6].toInt(), f[7].toInt()))
                    "V" -> vias.add(Via(f[1].toInt(), f[2].toInt(), f[3].toInt()))
                }
            } catch (_: Exception) {
            }
        }
        return b.copy(pads = pads, traces = traces, vias = vias, counters = counters)
    }
}
