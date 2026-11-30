package com.kam3ikaze.electronics.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kam3ikaze.electronics.core.CircuitResult
import com.kam3ikaze.electronics.core.CircuitSolver
import com.kam3ikaze.electronics.core.GridPt
import com.kam3ikaze.electronics.core.Part
import com.kam3ikaze.electronics.core.PartType
import com.kam3ikaze.electronics.core.PcbModel
import com.kam3ikaze.electronics.core.fmt
import com.kam3ikaze.electronics.data.Prefs
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

private const val COLS = 8

private class Palette(val line: Color, val sel: Color, val dot: Color, val grid: Color, val text: Color, val bad: Color)

private fun examples(): List<Pair<String, List<Part>>> {
    fun mk(vararg specs: Part): List<Part> = specs.mapIndexed { i, p -> p.copy(id = i + 1) }
    fun p(t: PartType, ax: Int, ay: Int, bx: Int, by: Int, v: Double = t.defaultValue, closed: Boolean = true) =
        Part(0, t, GridPt(ax, ay), GridPt(bx, by), v, closed)
    return listOf(
        "LED مع مقاومة" to mk(
            p(PartType.BATTERY, 1, 1, 1, 5, 9.0), p(PartType.WIRE, 1, 1, 2, 1), p(PartType.RESISTOR, 2, 1, 5, 1, 470.0),
            p(PartType.LED, 5, 1, 5, 5, 2.0), p(PartType.WIRE, 5, 5, 1, 5)),
        "مصباح ومفتاح" to mk(
            p(PartType.BATTERY, 1, 1, 1, 5, 9.0), p(PartType.SWITCH, 1, 1, 4, 1), p(PartType.BULB, 4, 1, 7, 1, 100.0),
            p(PartType.WIRE, 7, 1, 7, 5), p(PartType.WIRE, 7, 5, 1, 5)),
        "مقسّم جهد" to mk(
            p(PartType.BATTERY, 1, 1, 1, 5, 12.0), p(PartType.WIRE, 1, 1, 4, 1), p(PartType.RESISTOR, 4, 1, 4, 3, 1000.0),
            p(PartType.RESISTOR, 4, 3, 4, 5, 2000.0), p(PartType.WIRE, 4, 5, 1, 5)),
        "LED متوازيان" to mk(
            p(PartType.BATTERY, 1, 1, 1, 5, 9.0), p(PartType.WIRE, 1, 1, 2, 1), p(PartType.RESISTOR, 2, 1, 4, 1, 220.0),
            p(PartType.WIRE, 4, 1, 6, 1), p(PartType.LED, 4, 1, 4, 5, 2.0), p(PartType.LED, 6, 1, 6, 5, 2.2),
            p(PartType.WIRE, 4, 5, 6, 5), p(PartType.WIRE, 4, 5, 1, 5)),
    )
}

@Composable
fun CircuitScreen(prefs: Prefs) {
    var parts by remember { mutableStateOf(CircuitSolver.deserialize(prefs.circuit)) }
    var history by remember { mutableStateOf(listOf<List<Part>>()) }
    var tool by remember { mutableStateOf<PartType?>(PartType.RESISTOR) }
    var selected by remember { mutableStateOf<Int?>(null) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var dragStart by remember { mutableStateOf<GridPt?>(null) }
    var dragNow by remember { mutableStateOf<GridPt?>(null) }
    var menu by remember { mutableStateOf(false) }

    val result = remember(parts) { CircuitSolver.solve(parts) }
    LaunchedEffect(parts) { prefs.circuit = CircuitSolver.serialize(parts) }

    fun commit(new: List<Part>) {
        history = (history + listOf(parts)).takeLast(40)
        parts = new
    }
    fun nextId() = (parts.maxOfOrNull { it.id } ?: 0) + 1

    val cell = if (size.width > 0) size.width / COLS.toFloat() else 1f
    val rows = if (size.height > 0) (size.height / cell).toInt().coerceAtLeast(3) else 3
    // قيم محدَّثة تقرؤها معالِجات اللمس (التي تُنشأ مرة واحدة) دون أن تبقى على قيمة قديمة
    val cellNow by rememberUpdatedState(cell)
    val rowsNow by rememberUpdatedState(rows)
    fun snap(o: Offset) = GridPt(
        ((o.x / cellNow) - 0.5f).roundToInt().coerceIn(0, COLS - 1),
        ((o.y / cellNow) - 0.5f).roundToInt().coerceIn(0, rowsNow - 1),
    )

    val trans = rememberInfiniteTransition(label = "cur")
    val phase by trans.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart), label = "ph")
    val tm = rememberTextMeasurer()
    val pal = Palette(
        line = MaterialTheme.colorScheme.onSurface, sel = MaterialTheme.colorScheme.primary,
        dot = MaterialTheme.colorScheme.secondary, grid = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
        text = MaterialTheme.colorScheme.onSurfaceVariant, bad = MaterialTheme.colorScheme.error,
    )
    val bg = MaterialTheme.colorScheme.surface

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("🔌 الدوائر", fontWeight = FontWeight.Black, fontSize = 18.sp, color = MaterialTheme.colorScheme.primary)
            Box {
                OutlinedButton(onClick = { menu = true }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)) { Text("أمثلة ▾") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    examples().forEach { (name, list) ->
                        DropdownMenuItem(text = { Text(name) }, onClick = { commit(list); selected = null; menu = false })
                    }
                }
            }
            OutlinedButton(onClick = {
                history.lastOrNull()?.let { parts = it; history = history.dropLast(1); selected = null }
            }, enabled = history.isNotEmpty(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)) { Text("↩ تراجع") }
            OutlinedButton(onClick = { commit(emptyList()); selected = null }, enabled = parts.isNotEmpty(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)) { Text("مسح") }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = tool == null, onClick = { tool = null }, label = { Text("☝ تحديد") })
            PartType.entries.forEach { t ->
                FilterChip(selected = tool == t, onClick = { tool = t; selected = null }, label = { Text(t.label) })
            }
        }

        Box(
            Modifier.weight(1f).fillMaxWidth().padding(8.dp).background(bg, androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                .onSizeChanged { size = it }
                .pointerInput(Unit) {
                    detectTapGestures { o ->
                        var best: Part? = null
                        var bestD = cellNow * 0.35f
                        for (p in parts) {
                            val d = PcbModel.distPointSeg(
                                o.x.toDouble(), o.y.toDouble(),
                                (p.a.x + 0.5) * cellNow, (p.a.y + 0.5) * cellNow, (p.b.x + 0.5) * cellNow, (p.b.y + 0.5) * cellNow,
                            ).toFloat()
                            if (d < bestD) { bestD = d; best = p }
                        }
                        val hit = best
                        if (hit == null) selected = null
                        else {
                            if (hit.type == PartType.SWITCH && tool == null) {
                                parts = parts.map { if (it.id == hit.id) it.copy(closed = !it.closed) else it }
                            }
                            selected = hit.id
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { o -> dragStart = snap(o); dragNow = dragStart },
                        onDrag = { change, _ -> dragNow = snap(change.position) },
                        onDragEnd = {
                            val a = dragStart; val b = dragNow; val t = tool
                            if (a != null && b != null && a != b && t != null) {
                                val id = nextId()
                                commit(parts + Part(id, t, a, b, t.defaultValue, true))
                                selected = if (t == PartType.WIRE) null else id
                            }
                            dragStart = null; dragNow = null
                        },
                        onDragCancel = { dragStart = null; dragNow = null },
                    )
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                for (gx in 0 until COLS) for (gy in 0 until rows) {
                    drawCircle(pal.grid, 3f, Offset((gx + 0.5f) * cell, (gy + 0.5f) * cell))
                }
                for (p in parts) drawPart(p, cell, p.id == selected, result, phase, pal, tm)
                val a = dragStart; val b = dragNow
                if (a != null && b != null && a != b) {
                    drawLine(pal.sel.copy(alpha = 0.6f), Offset((a.x + 0.5f) * cell, (a.y + 0.5f) * cell),
                        Offset((b.x + 0.5f) * cell, (b.y + 0.5f) * cell), 6f)
                }
                for (p in parts) for (pt in listOf(p.a, p.b)) {
                    drawCircle(pal.line, 5f, Offset((pt.x + 0.5f) * cell, (pt.y + 0.5f) * cell))
                }
            }
            if (parts.isEmpty()) {
                Text(
                    "اختر قطعة من الشريط ثم اسحب بين نقطتين على الشبكة لتركيبها.\nابدأ ببطارية، أو جرّب «أمثلة».",
                    Modifier.align(Alignment.Center).padding(24.dp), color = pal.text, fontSize = 14.sp,
                )
            }
        }

        InfoPanel(parts, selected, result, onChange = { upd -> parts = parts.map { if (it.id == upd.id) upd else it } },
            onDelete = { id -> commit(parts.filter { it.id != id }); selected = null })
    }
}

@Composable
private fun InfoPanel(parts: List<Part>, selected: Int?, result: CircuitResult, onChange: (Part) -> Unit, onDelete: (Int) -> Unit) {
    val sel = parts.firstOrNull { it.id == selected }
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (sel != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(sel.type.label, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (sel.type == PartType.SWITCH) {
                        Button(onClick = { onChange(sel.copy(closed = !sel.closed)) }) { Text(if (sel.closed) "افتح المفتاح" else "أغلق المفتاح") }
                    }
                    OutlinedButton(onClick = { onDelete(sel.id) }) { Text("🗑 حذف") }
                }
            }
            when (sel.type) {
                PartType.RESISTOR, PartType.BULB -> LogSlider("القيمة", sel.value, sel.type.min, sel.type.max, "Ω") { onChange(sel.copy(value = it)) }
                PartType.BATTERY -> LinSlider("الجهد", sel.value, sel.type.min, sel.type.max, "V") { onChange(sel.copy(value = it)) }
                PartType.LED, PartType.DIODE -> LinSlider("جهد التوصيل Vf", sel.value, sel.type.min, sel.type.max, "V") { onChange(sel.copy(value = it)) }
                else -> {}
            }
            val v = result.voltage[sel.id]; val i = result.current[sel.id]
            if (v != null && i != null) {
                Text("الجهد عليه: ${fmt(v, "V")}   •   التيار: ${fmt(i, "A")}   •   القدرة: ${fmt(abs(v * i), "W")}",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            }
        } else {
            val msg = result.message
            if (msg != null) Text(msg, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else if (result.warnings.isEmpty()) Text("✅ الدائرة تعمل. اضغط على أي عنصر لرؤية قيمه وتعديلها، وعلى المفتاح (في وضع التحديد) لتبديله.",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            result.warnings.forEach { Text("⚠️ $it", fontSize = 13.sp, color = MaterialTheme.colorScheme.error) }
        }
    }
}

private fun ledColor(vf: Double): Color = when {
    vf < 2.05 -> Color(0xFFFF3B30)
    vf < 2.15 -> Color(0xFFFFC400)
    vf < 2.6 -> Color(0xFF34C759)
    else -> Color(0xFF3D8BFF)
}

private fun DrawScope.drawPart(p: Part, cell: Float, sel: Boolean, res: CircuitResult, phase: Float, pal: Palette, tm: TextMeasurer) {
    val a = Offset((p.a.x + 0.5f) * cell, (p.a.y + 0.5f) * cell)
    val b = Offset((p.b.x + 0.5f) * cell, (p.b.y + 0.5f) * cell)
    val dx = b.x - a.x
    val dy = b.y - a.y
    val len = hypot(dx, dy)
    if (len < 1f) return
    val angle = (atan2(dy, dx) * 180.0 / PI).toFloat()
    val mid = Offset((a.x + b.x) / 2, (a.y + b.y) / 2)
    val cur = res.current[p.id] ?: 0.0
    val volt = res.voltage[p.id] ?: 0.0
    val col = if (sel) pal.sel else pal.line
    val sw = if (sel) 7f else 5f
    val s = min(cell * 0.9f, len * 0.7f)

    if (p.type == PartType.WIRE) {
        drawLine(col, a, b, sw)
    } else {
        // سطوع
        val lit = p.id in res.conducting
        val power = abs(cur * volt)
        val burnt = p.type == PartType.LED && abs(cur) > 0.030
        rotate(angle, mid) {
            val y = mid.y
            val l = mid.x - len / 2
            val r = mid.x + len / 2
            fun h(x1: Float, x2: Float) = drawLine(col, Offset(x1, y), Offset(x2, y), sw)
            when (p.type) {
                PartType.RESISTOR -> {
                    h(l, mid.x - s / 2); h(mid.x + s / 2, r)
                    drawRect(col, Offset(mid.x - s / 2, y - s * 0.18f), Size(s, s * 0.36f), style = Stroke(sw))
                }
                PartType.BATTERY -> {
                    h(l, mid.x - s * 0.12f); h(mid.x + s * 0.12f, r)
                    drawLine(col, Offset(mid.x - s * 0.12f, y - s * 0.34f), Offset(mid.x - s * 0.12f, y + s * 0.34f), sw)
                    drawLine(col, Offset(mid.x + s * 0.12f, y - s * 0.18f), Offset(mid.x + s * 0.12f, y + s * 0.18f), sw * 2f)
                }
                PartType.LED, PartType.DIODE -> {
                    val on = lit
                    val lc = ledColor(p.value)
                    if (p.type == PartType.LED && on) {
                        val br = (abs(cur) / 0.02).coerceIn(0.1, 1.2).toFloat()
                        drawCircle(lc.copy(alpha = (0.55f * br).coerceAtMost(0.9f)), s * (0.55f + 0.3f * br), mid)
                    }
                    h(l, mid.x - s * 0.25f); h(mid.x + s * 0.25f, r)
                    val tri = Path().apply {
                        moveTo(mid.x - s * 0.25f, y - s * 0.28f)
                        lineTo(mid.x - s * 0.25f, y + s * 0.28f)
                        lineTo(mid.x + s * 0.25f, y)
                        close()
                    }
                    if (p.type == PartType.LED) drawPath(tri, lc.copy(alpha = if (on) 0.95f else 0.25f))
                    drawPath(tri, col, style = Stroke(sw))
                    drawLine(col, Offset(mid.x + s * 0.25f, y - s * 0.28f), Offset(mid.x + s * 0.25f, y + s * 0.28f), sw)
                    if (burnt) {
                        drawLine(pal.bad, Offset(mid.x - s * 0.4f, y - s * 0.4f), Offset(mid.x + s * 0.4f, y + s * 0.4f), 7f)
                        drawLine(pal.bad, Offset(mid.x - s * 0.4f, y + s * 0.4f), Offset(mid.x + s * 0.4f, y - s * 0.4f), 7f)
                    }
                }
                PartType.BULB -> {
                    val br = (power / 0.8).coerceIn(0.0, 1.0).toFloat()
                    if (br > 0.01f) drawCircle(Color(0xFFFFE066).copy(alpha = 0.25f + 0.65f * br), s * (0.4f + 0.3f * br), mid)
                    h(l, mid.x - s * 0.32f); h(mid.x + s * 0.32f, r)
                    drawCircle(col, s * 0.32f, mid, style = Stroke(sw))
                    val k = s * 0.32f * 0.707f
                    drawLine(col, Offset(mid.x - k, y - k), Offset(mid.x + k, y + k), sw * 0.7f)
                    drawLine(col, Offset(mid.x - k, y + k), Offset(mid.x + k, y - k), sw * 0.7f)
                }
                PartType.SWITCH -> {
                    h(l, mid.x - s * 0.3f); h(mid.x + s * 0.3f, r)
                    drawCircle(col, 6f, Offset(mid.x - s * 0.3f, y))
                    drawCircle(col, 6f, Offset(mid.x + s * 0.3f, y))
                    if (p.closed) drawLine(col, Offset(mid.x - s * 0.3f, y), Offset(mid.x + s * 0.3f, y), sw)
                    else drawLine(col, Offset(mid.x - s * 0.3f, y), Offset(mid.x + s * 0.28f, y - s * 0.35f), sw)
                }
                else -> h(l, r)
            }
        }
    }

    // حركة التيار
    if (abs(cur) > 1e-5) {
        val dir = (if (p.type == PartType.BATTERY) -cur else cur).let { if (it >= 0) 1f else -1f }
        val count = (len / (cell * 0.5f)).toInt().coerceAtLeast(1)
        for (k in 0 until count) {
            var t = (k + phase * dir) / count
            t -= kotlin.math.floor(t)
            val pt = Offset(a.x + dx * t, a.y + dy * t)
            drawCircle(pal.dot, 4f, pt)
        }
    }

    // تسمية القيمة والقياس
    if (p.type != PartType.WIRE) {
        val name = when (p.type) {
            PartType.BATTERY -> fmt(p.value, "V")
            PartType.RESISTOR, PartType.BULB -> fmt(p.value, "Ω")
            PartType.SWITCH -> if (p.closed) "مغلق" else "مفتوح"
            PartType.LED -> "LED"
            else -> "D"
        }
        val meas = if (res.message == null) fmt(abs(cur), "A") else ""
        val text = if (meas.isEmpty()) name else "$name\n$meas"
        val layout = tm.measure(text, TextStyle(fontSize = 10.sp, color = pal.text, fontWeight = FontWeight.Medium))
        val horizontal = abs(dx) >= abs(dy)
        val tl = if (horizontal) Offset(mid.x - layout.size.width / 2f, mid.y + cell * 0.22f)
        else Offset(mid.x + cell * 0.2f, mid.y - layout.size.height / 2f)
        drawText(layout, topLeft = tl)
        if (p.type == PartType.BATTERY) {
            val plus = tm.measure("+", TextStyle(fontSize = 14.sp, color = pal.dot, fontWeight = FontWeight.Black))
            drawText(plus, topLeft = Offset(a.x - plus.size.width / 2f - (dy / len) * cell * 0.3f, a.y - plus.size.height / 2f + (dx / len) * cell * 0.3f - cell * 0.15f))
        }
    }
}
