package com.kam3ikaze.electronics.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kam3ikaze.electronics.core.fmt
import com.kam3ikaze.electronics.core.trimNum
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

private data class Sim(val icon: String, val title: String, val desc: String)

private val SIMS = listOf(
    Sim("⚡", "قانون أوم", "V = I·R مع حركة الإلكترونات في الدائرة"),
    Sim("🔗", "توالي وتوازي", "المقاومة المكافئة لثلاث مقاومات"),
    Sim("➗", "مقسّم الجهد", "الخرج مع الحمل وبدونه"),
    Sim("🔋", "شحن وتفريغ المكثف RC", "منحنى الجهد وثابت الزمن τ"),
    Sim("💡", "حاسبة مقاومة الـ LED", "احسب المقاومة الآمنة وأقرب قيمة قياسية"),
    Sim("⏱️", "مؤقّت NE555 (متذبذب)", "التردد ودورة التشغيل وشكل الموجة"),
    Sim("〰️", "مرشّح RC", "تردد القطع ومنحنى الاستجابة (Bode)"),
)

@Composable
fun SimulatorsScreen() {
    var sel by rememberSaveable { mutableIntStateOf(-1) }
    BackHandler(enabled = sel >= 0) { sel = -1 }
    if (sel < 0) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("🧪 المحاكيات الإلكترونية", fontSize = 22.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
            Text("حرّك المنزلقات وراقب النتائج لحظياً.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            SIMS.forEachIndexed { i, s ->
                Row(
                    Modifier.fillMaxWidth().clickable { sel = i }
                        .background2().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(s.icon, fontSize = 26.sp)
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(s.title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(s.desc, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    } else {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { sel = -1 }) { Text("→ المحاكيات") }
                Text(SIMS[sel].icon + " " + SIMS[sel].title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
            when (sel) {
                0 -> OhmSim()
                1 -> SeriesParallelSim()
                2 -> DividerSim()
                3 -> RcSim()
                4 -> LedSim()
                5 -> Timer555Sim()
                else -> FilterSim()
            }
        }
    }
}

@Composable
private fun Modifier.background2(): Modifier {
    val c = MaterialTheme.colorScheme.surface
    return this.then(Modifier.background(c, androidx.compose.foundation.shape.RoundedCornerShape(14.dp)))
}

// ───────────────────────── قانون أوم ─────────────────────────
@Composable
private fun OhmSim() {
    var v by rememberSaveable { mutableDoubleStateOf(9.0) }
    var r by rememberSaveable { mutableDoubleStateOf(330.0) }
    val i = v / r
    Panel {
        FlowLoop(i)
        LinSlider("الجهد V", v, 0.0, 48.0, "V") { v = it }
        LogSlider("المقاومة R", r, 1.0, 1e6, "Ω") { r = it }
    }
    Panel {
        ResultRow("التيار I = V / R", fmt(i, "A"))
        ResultRow("القدرة P = V · I", fmt(v * i, "W"))
        ResultRow("الطاقة في الساعة", fmt(v * i * 3600, "J"))
        if (v * i > 0.25) Text("⚠️ القدرة أكبر من ¼ واط: مقاومة عادية ستسخن.", color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
    }
}

/** حلقة دائرة بنقاط تتحرك؛ السرعة تتدرج بحسب شدة التيار. */
@Composable
private fun FlowLoop(currentA: Double) {
    val trans = rememberInfiniteTransition(label = "flow")
    val phase by trans.animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart), label = "p")
    val speed = when {
        currentA < 1e-6 -> 0
        currentA < 1e-3 -> 1
        currentA < 1e-2 -> 2
        currentA < 0.1 -> 3
        else -> 4
    }
    val line = MaterialTheme.colorScheme.onSurfaceVariant
    val dot = MaterialTheme.colorScheme.secondary
    val body = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
        val m = 24f
        val l = m; val t = m; val rr = size.width - m; val b = size.height - m
        drawRect(line, Offset(l, t), androidx.compose.ui.geometry.Size(rr - l, b - t), style = Stroke(5f))
        // مقاومة أعلى الوسط
        val cx = (l + rr) / 2
        drawRect(body, Offset(cx - 40f, t - 12f), androidx.compose.ui.geometry.Size(80f, 24f))
        // بطارية يسار
        drawLine(line, Offset(l - 16f, (t + b) / 2 - 18f), Offset(l + 16f, (t + b) / 2 - 18f), strokeWidth = 6f)
        drawLine(line, Offset(l - 9f, (t + b) / 2 + 4f), Offset(l + 9f, (t + b) / 2 + 4f), strokeWidth = 10f)
        if (speed > 0) {
            val per = 2 * ((rr - l) + (b - t))
            val count = 18
            for (k in 0 until count) {
                var d = ((k.toFloat() / count) + phase * speed) % 1f
                d *= per
                val w = rr - l; val h = b - t
                val p = when {
                    d < w -> Offset(l + d, t)
                    d < w + h -> Offset(rr, t + (d - w))
                    d < 2 * w + h -> Offset(rr - (d - w - h), b)
                    else -> Offset(l, b - (d - 2 * w - h))
                }
                drawCircle(dot, 5f, p)
            }
        }
    }
}

// ───────────────────────── توالي وتوازي ─────────────────────────
@Composable
private fun SeriesParallelSim() {
    var r1 by rememberSaveable { mutableDoubleStateOf(100.0) }
    var r2 by rememberSaveable { mutableDoubleStateOf(220.0) }
    var r3 by rememberSaveable { mutableDoubleStateOf(470.0) }
    Panel {
        LogSlider("R1", r1, 1.0, 1e6, "Ω") { r1 = it }
        LogSlider("R2", r2, 1.0, 1e6, "Ω") { r2 = it }
        LogSlider("R3", r3, 1.0, 1e6, "Ω") { r3 = it }
    }
    Panel {
        ResultRow("على التوالي  R1+R2+R3", fmt(r1 + r2 + r3, "Ω"))
        ResultRow("على التوازي  1/(1/R1+1/R2+1/R3)", fmt(1.0 / (1 / r1 + 1 / r2 + 1 / r3), "Ω"))
        ResultRow("توازي R1 ∥ R2", fmt(r1 * r2 / (r1 + r2), "Ω"))
        Text("ملاحظة: المقاومة المكافئة للتوازي دائماً أصغر من أصغر مقاومة فيه.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ───────────────────────── مقسم الجهد ─────────────────────────
@Composable
private fun DividerSim() {
    var vin by rememberSaveable { mutableDoubleStateOf(12.0) }
    var r1 by rememberSaveable { mutableDoubleStateOf(10e3) }
    var r2 by rememberSaveable { mutableDoubleStateOf(4.7e3) }
    var loaded by rememberSaveable { mutableStateOf(false) }
    var rl by rememberSaveable { mutableDoubleStateOf(10e3) }
    val r2eff = if (loaded) r2 * rl / (r2 + rl) else r2
    val vout = vin * r2eff / (r1 + r2eff)
    val vNoLoad = vin * r2 / (r1 + r2)
    val bar = MaterialTheme.colorScheme.primary
    val bg = MaterialTheme.colorScheme.surfaceVariant
    Panel {
        LinSlider("جهد الدخل Vin", vin, 1.0, 48.0, "V") { vin = it }
        LogSlider("R1 (العلوية)", r1, 100.0, 1e6, "Ω") { r1 = it }
        LogSlider("R2 (السفلية)", r2, 100.0, 1e6, "Ω") { r2 = it }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = loaded, onCheckedChange = { loaded = it })
            Text("  وصل حمل على الخرج")
        }
        if (loaded) LogSlider("مقاومة الحمل RL", rl, 100.0, 1e6, "Ω") { rl = it }
    }
    Panel {
        Canvas(Modifier.fillMaxWidth().height(26.dp)) {
            drawRoundRect(bg, size = size, cornerRadius = androidx.compose.ui.geometry.CornerRadius(12f))
            drawRoundRect(bar, size = androidx.compose.ui.geometry.Size(size.width * (vout / vin).toFloat().coerceIn(0f, 1f), size.height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(12f))
        }
        ResultRow("Vout = Vin · R2 / (R1 + R2)", fmt(vout, "V"))
        ResultRow("النسبة Vout / Vin", trimNum(vout / vin * 100) + " %")
        if (loaded) {
            ResultRow("الخرج بلا حمل", fmt(vNoLoad, "V"))
            ResultRow("هبوط الجهد بسبب الحمل", fmt(vNoLoad - vout, "V"), MaterialTheme.colorScheme.error)
            Text("كلما صغر RL مقارنةً بـ R2 هبط الخرج. اجعل RL أكبر من R2 بعشرة أضعاف على الأقل.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        ResultRow("تيار المقسّم", fmt(vin / (r1 + r2eff), "A"))
    }
}

// ───────────────────────── مكثف RC ─────────────────────────
@Composable
private fun RcSim() {
    var vs by rememberSaveable { mutableDoubleStateOf(5.0) }
    var r by rememberSaveable { mutableDoubleStateOf(10e3) }
    var cap by rememberSaveable { mutableDoubleStateOf(100e-6) }
    var charging by rememberSaveable { mutableStateOf(true) }
    var tFrac by rememberSaveable { mutableDoubleStateOf(1.0) }  // بوحدة τ من 0..5
    val tau = r * cap
    val t = tFrac * tau
    val v = if (charging) vs * (1 - exp(-tFrac)) else vs * exp(-tFrac)
    val curve = MaterialTheme.colorScheme.primary
    val axis = MaterialTheme.colorScheme.outline
    val mark = MaterialTheme.colorScheme.secondary
    Panel {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = charging, onClick = { charging = true }, label = { Text("شحن") })
            FilterChip(selected = !charging, onClick = { charging = false }, label = { Text("تفريغ") })
        }
        LinSlider("جهد المصدر", vs, 1.0, 24.0, "V") { vs = it }
        LogSlider("المقاومة R", r, 100.0, 1e6, "Ω") { r = it }
        LogSlider("السعة C", cap, 1e-7, 1e-2, "F") { cap = it }
        LinSlider("الزمن t", tFrac, 0.0, 5.0, "τ", plain = true) { tFrac = it }
    }
    Panel {
        Canvas(Modifier.fillMaxWidth().height(170.dp)) {
            val w = size.width; val h = size.height
            drawLine(axis, Offset(0f, h - 2), Offset(w, h - 2), 2f)
            drawLine(axis, Offset(2f, 0f), Offset(2f, h), 2f)
            val path = Path()
            val n = 120
            for (k in 0..n) {
                val x = k / n.toFloat() * 5.0
                val y = if (charging) 1 - exp(-x) else exp(-x)
                val p = Offset((x / 5.0 * w).toFloat(), (h - 6 - y * (h - 12)).toFloat())
                if (k == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            drawPath(path, curve, style = Stroke(5f))
            for (k in 1..5) drawLine(axis, Offset(k / 5f * w, h - 2), Offset(k / 5f * w, h - 12), 2f)
            val y = if (charging) 1 - exp(-tFrac) else exp(-tFrac)
            val cx = (tFrac / 5.0 * w).toFloat()
            val cy = (h - 6 - y * (h - 12)).toFloat()
            drawLine(mark, Offset(cx, h), Offset(cx, cy), 2f)
            drawCircle(mark, 9f, Offset(cx, cy))
        }
        ResultRow("ثابت الزمن τ = R·C", fmt(tau, "s"))
        ResultRow("الزمن الحالي", fmt(t, "s"))
        ResultRow("جهد المكثف", fmt(v, "V"))
        ResultRow("نسبة من القيمة النهائية", trimNum((if (charging) v / vs else 1 - v / vs) * 100) + " %")
        ResultRow("التيار الآن", fmt((if (charging) vs - v else v) / r, "A"))
        Text("بعد 5τ يصل المكثف إلى ≈ 99.3% من الجهد النهائي.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ───────────────────────── حاسبة LED ─────────────────────────
private val E24 = listOf(1.0, 1.1, 1.2, 1.3, 1.5, 1.6, 1.8, 2.0, 2.2, 2.4, 2.7, 3.0, 3.3, 3.6, 3.9, 4.3, 4.7, 5.1, 5.6, 6.2, 6.8, 7.5, 8.2, 9.1)

private fun nextE24Up(v: Double): Double {
    if (v <= 0) return 1.0
    val base = 10.0.pow(floor(log10(v)))
    val m = v / base
    val pick = E24.firstOrNull { it >= m - 1e-9 } ?: 10.0
    return pick * base
}

@Composable
private fun LedSim() {
    var vs by rememberSaveable { mutableDoubleStateOf(9.0) }
    var vf by rememberSaveable { mutableDoubleStateOf(2.0) }
    var ma by rememberSaveable { mutableDoubleStateOf(15.0) }
    Panel {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("أحمر" to 2.0, "أصفر" to 2.1, "أخضر" to 2.2, "أزرق" to 3.0, "أبيض" to 3.2).forEach { (n, f) ->
                FilterChip(selected = abs(vf - f) < 0.01, onClick = { vf = f }, label = { Text(n, fontSize = 12.sp) })
            }
        }
        LinSlider("جهد المصدر", vs, 3.0, 24.0, "V") { vs = it }
        LinSlider("جهد LED (Vf)", vf, 1.6, 3.6, "V") { vf = it }
        LinSlider("التيار المطلوب", ma, 1.0, 30.0, "mA") { ma = it }
    }
    val i = ma / 1000
    Panel {
        if (vs <= vf) {
            Text("⚠️ جهد المصدر يجب أن يكون أكبر من Vf ليضيء الـ LED.", color = MaterialTheme.colorScheme.error)
        } else {
            val rExact = (vs - vf) / i
            val rStd = nextE24Up(rExact)
            val iAct = (vs - vf) / rStd
            ResultRow("R = (Vs − Vf) / I", fmt(rExact, "Ω"))
            ResultRow("أقرب قيمة قياسية (E24) للأعلى", fmt(rStd, "Ω"))
            ResultRow("التيار الفعلي", fmt(iAct, "A"))
            ResultRow("القدرة على المقاومة", fmt(iAct * iAct * rStd, "W"))
            ResultRow("القدرة على LED", fmt(iAct * vf, "W"))
            if (iAct * iAct * rStd > 0.25) Text("⚠️ استخدم مقاومة بقدرة أكبر من ¼ واط.", color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
            if (iAct > 0.025) Text("⚠️ التيار أعلى من الحد المعتاد (≈ 20 mA) لمعظم LED.", color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
        }
    }
}

// ───────────────────────── NE555 ─────────────────────────
@Composable
private fun Timer555Sim() {
    var r1 by rememberSaveable { mutableDoubleStateOf(1e3) }
    var r2 by rememberSaveable { mutableDoubleStateOf(10e3) }
    var cap by rememberSaveable { mutableDoubleStateOf(10e-6) }
    val th = 0.693 * (r1 + r2) * cap
    val tl = 0.693 * r2 * cap
    val period = th + tl
    val f = 1 / period
    val duty = th / period
    val wave = MaterialTheme.colorScheme.primary
    val axis = MaterialTheme.colorScheme.outline
    Panel {
        LogSlider("R1", r1, 100.0, 1e6, "Ω") { r1 = it }
        LogSlider("R2", r2, 100.0, 1e6, "Ω") { r2 = it }
        LogSlider("C", cap, 1e-9, 1e-3, "F") { cap = it }
    }
    Panel {
        Canvas(Modifier.fillMaxWidth().height(110.dp)) {
            val w = size.width; val h = size.height
            val cycles = 3
            val path = Path()
            var x = 0f
            val pw = w / cycles
            val hi = 10f; val lo = h - 10f
            path.moveTo(0f, lo)
            for (k in 0 until cycles) {
                val xh = x + (pw * duty).toFloat()
                path.lineTo(x, hi); path.lineTo(xh, hi); path.lineTo(xh, lo)
                x += pw
                path.lineTo(x, lo)
            }
            drawLine(axis, Offset(0f, lo), Offset(w, lo), 1.5f)
            drawPath(path, wave, style = Stroke(5f))
        }
        ResultRow("التردد f = 1.44 / ((R1+2R2)·C)", fmt(1.44 / ((r1 + 2 * r2) * cap), "Hz"))
        ResultRow("زمن الارتفاع t_high", fmt(th, "s"))
        ResultRow("زمن الانخفاض t_low", fmt(tl, "s"))
        ResultRow("دورة التشغيل (Duty)", trimNum(duty * 100) + " %")
        ResultRow("الدورة الكاملة T", fmt(period, "s"))
        Text("ملاحظة: في الدائرة القياسية دورة التشغيل أكبر من 50% دائماً، وتقترب منها كلما كبر R2 مقارنةً بـ R1.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ───────────────────────── مرشح RC ─────────────────────────
@Composable
private fun FilterSim() {
    var r by rememberSaveable { mutableDoubleStateOf(1.6e3) }
    var cap by rememberSaveable { mutableDoubleStateOf(100e-9) }
    var lowPass by rememberSaveable { mutableStateOf(true) }
    var fin by rememberSaveable { mutableDoubleStateOf(1000.0) }
    val fc = 1 / (2 * PI * r * cap)
    fun gain(f: Double): Double { val x = f / fc; return if (lowPass) 1 / sqrt(1 + x * x) else x / sqrt(1 + x * x) }
    val db = 20 * log10(gain(fin))
    val curve = MaterialTheme.colorScheme.primary
    val axis = MaterialTheme.colorScheme.outline
    val mark = MaterialTheme.colorScheme.secondary
    Panel {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = lowPass, onClick = { lowPass = true }, label = { Text("ممرِّر منخفض") })
            FilterChip(selected = !lowPass, onClick = { lowPass = false }, label = { Text("ممرِّر مرتفع") })
        }
        LogSlider("R", r, 100.0, 1e6, "Ω") { r = it }
        LogSlider("C", cap, 1e-10, 1e-5, "F") { cap = it }
        LogSlider("تردد الإشارة", fin, 1.0, 1e6, "Hz") { fin = it }
    }
    Panel {
        Canvas(Modifier.fillMaxWidth().height(170.dp)) {
            val w = size.width; val h = size.height
            val fMin = 1.0; val fMax = 1e6
            val dbMin = -60.0
            fun px(f: Double) = (ln(f / fMin) / ln(fMax / fMin) * w).toFloat()
            fun py(d: Double) = (h * (1 - (d - dbMin) / (0 - dbMin)).coerceIn(0.0, 1.0)).toFloat()
            drawLine(axis, Offset(0f, py(0.0)), Offset(w, py(0.0)), 1.5f)
            drawLine(axis, Offset(0f, py(-3.0)), Offset(w, py(-3.0)), 1f)
            val path = Path()
            val n = 160
            for (k in 0..n) {
                val f = fMin * (fMax / fMin).pow(k / n.toDouble())
                val d = 20 * log10(gain(f))
                val p = Offset(px(f), py(d))
                if (k == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            drawPath(path, curve, style = Stroke(5f))
            drawLine(axis, Offset(px(fc.coerceIn(fMin, fMax)), 0f), Offset(px(fc.coerceIn(fMin, fMax)), h), 1.5f)
            drawCircle(mark, 9f, Offset(px(fin), py(db)))
        }
        ResultRow("تردد القطع fc = 1/(2πRC)", fmt(fc, "Hz"))
        ResultRow("الكسب عند التردد المختار", trimNum(gain(fin), 3) + "  (" + trimNum(db, 3) + " dB)")
        ResultRow("سعة الخرج لمدخل 1 V", fmt(gain(fin), "V"))
        Text("عند fc ينخفض الكسب إلى 0.707 (−3 dB). الميل بعده 20 dB لكل عقد.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
