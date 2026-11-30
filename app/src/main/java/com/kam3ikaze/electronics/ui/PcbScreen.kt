package com.kam3ikaze.electronics.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as GCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.kam3ikaze.electronics.core.Board
import com.kam3ikaze.electronics.core.Footprint
import com.kam3ikaze.electronics.core.Layer
import com.kam3ikaze.electronics.core.PcbModel
import com.kam3ikaze.electronics.data.Prefs
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

private enum class PcbTool(val label: String) {
    PAN("✋ تحريك"), PART("🧩 قطعة"), TRACE("〰 أثر"), VIA("⭕ فيا"), DELETE("🗑 حذف"),
}

private val BOARD_BG = Color(0xFF0B3D2E)
private val BOARD_EDGE = Color(0xFFD4AF37)
private val GRID_DOT = Color(0x55FFFFFF)
private val TOP_COPPER = Color(0xFFE0483E)
private val BOTTOM_COPPER = Color(0xFF3D8BFF)
private val PAD_GOLD = Color(0xFFE5C158)
private val HOLE = Color(0xFF05140F)
private val LABEL = Color(0xFFEAF5EE)

private fun layerColor(l: Layer) = if (l == Layer.TOP) TOP_COPPER else BOTTOM_COPPER

@Composable
fun PcbScreen(prefs: Prefs) {
    val context = LocalContext.current
    var board by remember { mutableStateOf(if (prefs.pcb.isBlank()) Board() else PcbModel.deserialize(prefs.pcb)) }
    var history by remember { mutableStateOf(listOf<Board>()) }
    var tool by remember { mutableStateOf(PcbTool.PART) }
    var footprint by remember { mutableStateOf(Footprint.RES) }
    var rotated by remember { mutableStateOf(false) }
    var layer by remember { mutableStateOf(Layer.TOP) }
    var width by remember { mutableIntStateOf(12) }
    var cellDp by remember { mutableIntStateOf(32) }
    var dragStart by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var dragNow by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var showReport by remember { mutableStateOf(false) }

    val tm = rememberTextMeasurer()
    val density = LocalDensity.current
    val cellPx = with(density) { cellDp.dp.toPx() }
    val cellNow by rememberUpdatedState(cellPx)
    val report = remember(board) { PcbModel.check(board) }
    LaunchedEffect(board) { prefs.pcb = PcbModel.serialize(board) }

    fun commit(b: Board) {
        if (b !== board) {
            history = (history + listOf(board)).takeLast(40)
            board = b
        }
    }
    fun snap(o: Offset): Pair<Int, Int> = Pair(
        ((o.x / cellNow) - 0.5f).roundToInt().coerceIn(0, board.cols - 1),
        ((o.y / cellNow) - 0.5f).roundToInt().coerceIn(0, board.rows - 1),
    )

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("🟩 PCB", fontWeight = FontWeight.Black, fontSize = 18.sp, color = MaterialTheme.colorScheme.primary)
            val pp = PaddingValues(horizontal = 10.dp)
            OutlinedButton(onClick = { history.lastOrNull()?.let { board = it; history = history.dropLast(1) } },
                enabled = history.isNotEmpty(), contentPadding = pp) { Text("↩") }
            OutlinedButton(onClick = { cellDp = (cellDp - 6).coerceAtLeast(18) }, contentPadding = pp) { Text("−") }
            OutlinedButton(onClick = { cellDp = (cellDp + 6).coerceAtMost(60) }, contentPadding = pp) { Text("+") }
            OutlinedButton(onClick = { exportPng(context, board, tm) }, contentPadding = pp) { Text("📤 PNG") }
            OutlinedButton(onClick = { commit(Board(board.cols, board.rows)) }, enabled = board.pads.isNotEmpty() || board.traces.isNotEmpty(),
                contentPadding = pp) { Text("مسح") }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PcbTool.entries.forEach { t -> FilterChip(selected = tool == t, onClick = { tool = t }, label = { Text(t.label) }) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            when (tool) {
                PcbTool.PART -> {
                    Footprint.entries.forEach { f -> FilterChip(selected = footprint == f, onClick = { footprint = f }, label = { Text(f.label) }) }
                    FilterChip(selected = rotated, onClick = { rotated = !rotated }, label = { Text("↻ تدوير") })
                }
                PcbTool.TRACE -> {
                    Layer.entries.forEach { l -> FilterChip(selected = layer == l, onClick = { layer = l }, label = { Text("طبقة " + l.label) }) }
                    listOf(12, 24, 48).forEach { w -> FilterChip(selected = width == w, onClick = { width = w }, label = { Text("$w mil") }) }
                }
                PcbTool.DELETE -> Layer.entries.forEach { l ->
                    FilterChip(selected = layer == l, onClick = { layer = l }, label = { Text("حذف أثر " + l.label) })
                }
                else -> Layer.entries.forEach { l -> FilterChip(selected = layer == l, onClick = { layer = l }, label = { Text("الطبقة النشطة: " + l.label) }) }
            }
            if (tool == PcbTool.PAN) {
                listOf(16 to 12, 24 to 16, 36 to 24).forEach { (c, r) ->
                    FilterChip(selected = board.cols == c, onClick = {
                        commit(board.copy(cols = c, rows = r,
                            pads = board.pads.filter { it.x < c && it.y < r },
                            traces = board.traces.filter { it.x1 < c && it.x2 < c && it.y1 < r && it.y2 < r },
                            vias = board.vias.filter { it.x < c && it.y < r }))
                    }, label = { Text("لوحة $c×$r") })
                }
            }
        }

        val hs = rememberScrollState()
        val vs = rememberScrollState()
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(8.dp).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                .horizontalScroll(hs, enabled = tool == PcbTool.PAN)
                .verticalScroll(vs, enabled = tool == PcbTool.PAN),
        ) {
            Canvas(
                Modifier.size((cellDp * board.cols).dp, (cellDp * board.rows).dp)
                    .pointerInput(Unit) {
                        detectTapGestures { o ->
                            val (gx, gy) = snap(o)
                            when (tool) {
                                PcbTool.PART -> commit(PcbModel.placeFootprint(board, footprint, gx, gy, rotated))
                                PcbTool.VIA -> commit(PcbModel.addVia(board, gx, gy))
                                PcbTool.DELETE -> commit(PcbModel.deleteAt(board, o.x / cellNow - 0.5, o.y / cellNow - 0.5, layer))
                                else -> {}
                            }
                        }
                    }
                    .pointerInput(tool) {
                        // السحب يُفعَّل لأداة الأثر فقط حتى لا يمنع تمرير اللوحة في وضع التحريك
                        if (tool == PcbTool.TRACE) detectDragGestures(
                            onDragStart = { o -> if (tool == PcbTool.TRACE) { dragStart = snap(o); dragNow = dragStart } },
                            onDrag = { change, _ -> if (tool == PcbTool.TRACE) dragNow = snap(change.position) },
                            onDragEnd = {
                                val a = dragStart; val b = dragNow
                                if (tool == PcbTool.TRACE && a != null && b != null && a != b) {
                                    commit(PcbModel.addTrace(board, layer, a.first, a.second, b.first, b.second, width))
                                }
                                dragStart = null; dragNow = null
                            },
                            onDragCancel = { dragStart = null; dragNow = null },
                        )
                    },
            ) {
                val a = dragStart; val b = dragNow
                val prev = if (a != null && b != null) PcbModel.routeSegments(a.first, a.second, b.first, b.second) else emptyList()
                drawBoard(board, cellPx, layer, tm, prev, layer, width)
            }
        }

        // ملخص الفحص
        Column(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).clickable { showReport = !showReport }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            val ok = report.errors.isEmpty()
            Text(
                (if (ok) "✅" else "❌") + " فحص القواعد: ${report.errors.size} أخطاء • ${report.warnings.size} تنبيهات • ${report.netCount} شبكة " +
                    (if (showReport) "▴" else "▾"),
                fontWeight = FontWeight.Bold, fontSize = 13.sp,
                color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
            if (showReport) {
                report.errors.forEach { Text("❌ $it", fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
                report.warnings.forEach { Text("⚠️ $it", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary) }
                if (report.errors.isEmpty() && report.warnings.isEmpty()) Text("لا توجد ملاحظات.", fontSize = 12.sp)
                Text("نصيحة: الأثر يبدأ وينتهي عند أقطاب أو فيا. أثر بزاوية غير 0/45/90 يُقسَّم تلقائياً. القطب يصل الطبقتين (ثقب منفّذ).",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun DrawScope.drawBoard(
    b: Board, cell: Float, active: Layer, tm: TextMeasurer,
    preview: List<Pair<Pair<Int, Int>, Pair<Int, Int>>>, previewLayer: Layer, previewWidth: Int,
    labels: Boolean = cell >= 26f,
) {
    fun pt(x: Int, y: Int) = Offset((x + 0.5f) * cell, (y + 0.5f) * cell)
    val w = b.cols * cell
    val h = b.rows * cell
    drawRect(BOARD_BG, Offset.Zero, Size(w, h))
    drawRect(BOARD_EDGE, Offset.Zero, Size(w, h), style = Stroke(4f))
    for (gx in 0 until b.cols) for (gy in 0 until b.rows) drawCircle(GRID_DOT, 2f, pt(gx, gy))

    // الطبقة غير النشطة أولاً بشفافية
    for (l in listOf(if (active == Layer.TOP) Layer.BOTTOM else Layer.TOP, active)) {
        val alpha = if (l == active) 1f else 0.5f
        for (t in b.traces) if (t.layer == l) {
            drawLine(layerColor(l).copy(alpha = alpha), pt(t.x1, t.y1), pt(t.x2, t.y2),
                strokeWidth = maxOf(t.widthMil / 100f * cell, 3f), cap = StrokeCap.Round)
        }
    }
    for ((p, q) in preview) {
        drawLine(layerColor(previewLayer).copy(alpha = 0.6f), pt(p.first, p.second), pt(q.first, q.second),
            strokeWidth = maxOf(previewWidth / 100f * cell, 3f), cap = StrokeCap.Round)
    }
    for (v in b.vias) {
        drawCircle(Color(0xFFB0B7BB), cell * 0.26f, pt(v.x, v.y))
        drawCircle(HOLE, cell * 0.11f, pt(v.x, v.y))
    }
    for (p in b.pads) {
        drawCircle(PAD_GOLD, cell * 0.34f, pt(p.x, p.y))
        drawCircle(HOLE, cell * 0.15f, pt(p.x, p.y))
        if (labels) {
            val lay = tm.measure(p.ref, TextStyle(fontSize = 8.sp, color = LABEL, fontWeight = FontWeight.Medium))
            drawText(lay, topLeft = Offset(p.x * cell + cell * 0.5f - lay.size.width / 2f, p.y * cell - lay.size.height * 0.55f + cell * 0.05f))
        }
    }
}

/** يرسم اللوحة في صورة PNG ويشاركها. */
private fun exportPng(context: Context, b: Board, tm: TextMeasurer) {
    val cell = 48f
    val w = (b.cols * cell).toInt()
    val h = (b.rows * cell).toInt()
    val img = ImageBitmap(w, h)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, GCanvas(img), Size(w.toFloat(), h.toFloat())) {
        drawBoard(b, cell, Layer.TOP, tm, emptyList(), Layer.TOP, 12, labels = true)
    }
    val dir = File(context.cacheDir, "shared").apply { mkdirs() }
    val file = File(dir, "pcb.png")
    FileOutputStream(file).use { img.asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "مشاركة تصميم PCB").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
