package com.kam3ikaze.electronics.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kam3ikaze.electronics.core.BandColor
import com.kam3ikaze.electronics.core.ResistorCode
import com.kam3ikaze.electronics.core.fmt
import com.kam3ikaze.electronics.core.parseEng
import com.kam3ikaze.electronics.core.trimNum
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

private val E24 = listOf(1.0, 1.1, 1.2, 1.3, 1.5, 1.6, 1.8, 2.0, 2.2, 2.4, 2.7, 3.0, 3.3, 3.6, 3.9, 4.3, 4.7, 5.1, 5.6, 6.2, 6.8, 7.5, 8.2, 9.1)

private fun nearestE24(v: Double): Double {
    if (v <= 0) return v
    val dec = floor(log10(v))
    val base = 10.0.pow(dec)
    val m = v / base
    val cands = E24 + 10.0
    val best = cands.minByOrNull { abs(it - m) } ?: m
    return best * base
}

private fun c(b: BandColor) = Color(b.argb)

@Composable
fun ResistorScreen() {
    var mode by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("🎨 المقاومة اللونية", fontSize = 22.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = mode == 0, onClick = { mode = 0 }, label = { Text("الألوان ← القيمة") })
            FilterChip(selected = mode == 1, onClick = { mode = 1 }, label = { Text("القيمة ← الألوان") })
        }
        if (mode == 0) ColorsToValue() else ValueToColors()
        Panel {
            Text("💡 كيف تقرأ المقاومة؟", fontWeight = FontWeight.Bold)
            Text("ابدأ من الطرف الأقرب إلى مجموعة النطاقات (النطاق الذهبي أو الفضي يكون في الطرف الأخير). " +
                "الأرقام أولاً، ثم المضاعف (عدد الأصفار)، ثم التسامح، وفي ستة نطاقات يأتي المعامل الحراري أخيراً.",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ColorsToValue() {
    var n by rememberSaveable { mutableIntStateOf(4) }
    var d1 by rememberSaveable { mutableIntStateOf(4) }
    var d2 by rememberSaveable { mutableIntStateOf(7) }
    var d3 by rememberSaveable { mutableIntStateOf(0) }
    var exp by rememberSaveable { mutableIntStateOf(2) }
    var tol by rememberSaveable { mutableIntStateOf(6) }   // ذهبي ±5%
    var tc by rememberSaveable { mutableIntStateOf(1) }

    val digits = if (n == 4) listOf(d1, d2) else listOf(d1, d2, d3)
    val value = ResistorCode.value(digits, exp)
    val (tolColor, tolPct) = ResistorCode.tolerances[tol]
    val (tcColor, tcPpm) = ResistorCode.tempCos[tc]

    val bands = buildList {
        digits.forEach { add(c(ResistorCode.digits[it])) }
        add(c(ResistorCode.multiplierColor(exp)))
        add(c(tolColor))
        if (n == 6) add(c(tcColor))
    }

    Panel {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(4, 5, 6).forEach { k ->
                FilterChip(selected = n == k, onClick = { n = k }, label = { Text("$k نطاقات") })
            }
        }
        ResistorCanvas(bands)
        ResultRow("القيمة", fmt(value, "Ω"))
        ResultRow("التسامح", "± ${trimNum(tolPct)}%")
        ResultRow("المدى الفعلي", fmt(value * (1 - tolPct / 100), "Ω") + " … " + fmt(value * (1 + tolPct / 100), "Ω"))
        if (n == 6) ResultRow("المعامل الحراري", "$tcPpm ppm/°C")
        val std = nearestE24(value)
        if (value > 0 && abs(std - value) / value > 0.005) {
            ResultRow("أقرب قيمة قياسية E24", fmt(std, "Ω"), MaterialTheme.colorScheme.secondary)
        }
    }

    Panel {
        BandPicker("الرقم الأول", ResistorCode.digits, d1, { "${ResistorCode.digits[it].name} ($it)" }) { d1 = it }
        BandPicker("الرقم الثاني", ResistorCode.digits, d2, { "${ResistorCode.digits[it].name} ($it)" }) { d2 = it }
        if (n != 4) BandPicker("الرقم الثالث", ResistorCode.digits, d3, { "${ResistorCode.digits[it].name} ($it)" }) { d3 = it }
        val mc = ResistorCode.multiplierExps.map { ResistorCode.multiplierColor(it) }
        BandPicker("المضاعف", mc, exp + 2, { "${mc[it].name} (×${fmt(10.0.pow(ResistorCode.multiplierExps[it]), "")})" }) { exp = it - 2 }
        BandPicker("التسامح", ResistorCode.tolerances.map { it.first }, tol,
            { "${ResistorCode.tolerances[it].first.name} (±${trimNum(ResistorCode.tolerances[it].second)}%)" }) { tol = it }
        if (n == 6) BandPicker("المعامل الحراري", ResistorCode.tempCos.map { it.first }, tc,
            { "${ResistorCode.tempCos[it].first.name} (${ResistorCode.tempCos[it].second} ppm)" }) { tc = it }
    }
}

@Composable
private fun ValueToColors() {
    var text by rememberSaveable { mutableStateOf("4.7k") }
    var n by rememberSaveable { mutableIntStateOf(4) }
    var tol by rememberSaveable { mutableIntStateOf(6) }
    val value = parseEng(text)
    val digitsN = if (n == 4) 2 else 3
    val res = value?.let { ResistorCode.bandsFor(it, digitsN) }

    Panel {
        OutlinedTextField(
            value = text, onValueChange = { text = it }, singleLine = true,
            label = { Text("القيمة (مثل 470 أو 4.7k أو 2M2 أو 0R47)") },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(4, 5).forEach { k -> FilterChip(selected = n == k, onClick = { n = k }, label = { Text("$k نطاقات") }) }
        }
        BandPicker("التسامح", ResistorCode.tolerances.map { it.first }, tol,
            { "${ResistorCode.tolerances[it].first.name} (±${trimNum(ResistorCode.tolerances[it].second)}%)" }) { tol = it }
    }

    Panel {
        if (value == null) {
            Text("اكتب قيمة صحيحة.", color = MaterialTheme.colorScheme.error)
        } else if (res == null) {
            Text("القيمة ${fmt(value, "Ω")} خارج مدى النطاقات (من 0.1 Ω إلى 99 GΩ تقريباً).", color = MaterialTheme.colorScheme.error)
        } else {
            val (ds, exp) = res
            val bands = buildList {
                ds.forEach { add(c(ResistorCode.digits[it])) }
                add(c(ResistorCode.multiplierColor(exp)))
                add(c(ResistorCode.tolerances[tol].first))
            }
            ResistorCanvas(bands)
            val names = buildList {
                ds.forEach { add(ResistorCode.digits[it].name) }
                add(ResistorCode.multiplierColor(exp).name)
                add(ResistorCode.tolerances[tol].first.name)
            }
            Text(names.joinToString("  ‹  "), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            val actual = ResistorCode.value(ds, exp)
            if (abs(actual - value) / maxOf(value, 1e-9) > 0.001) {
                Text("أقرب قيمة ممكنة بهذا العدد من النطاقات: ${fmt(actual, "Ω")}", color = MaterialTheme.colorScheme.secondary)
            }
        }
    }
}

@Composable
private fun BandPicker(title: String, colors: List<BandColor>, selected: Int, label: (Int) -> String, onSelect: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("$title: ${label(selected)}", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            colors.forEachIndexed { i, col ->
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(c(col))
                        .border(
                            if (i == selected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            CircleShape,
                        )
                        .clickable { onSelect(i) },
                )
            }
        }
    }
}

/** رسم المقاومة: جسم بيج وأسلاك وأشرطة ملونة، الأشرطة الأخيرة (التسامح…) تبتعد قليلاً. */
@Composable
fun ResistorCanvas(bands: List<Color>, modifier: Modifier = Modifier) {
    val wire = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier.fillMaxWidth().height(110.dp)) {
        val w = size.width
        val h = size.height
        val cy = h / 2
        drawLine(wire, Offset(0f, cy), Offset(w, cy), strokeWidth = 8f)
        val bodyL = w * 0.16f
        val bodyR = w * 0.84f
        val bodyH = h * 0.62f
        drawRoundRect(Color(0xFFD9B77E), Offset(bodyL, cy - bodyH / 2), Size(bodyR - bodyL, bodyH), CornerRadius(bodyH / 2.4f))
        drawRoundRect(Color(0x33000000), Offset(bodyL, cy - bodyH / 2), Size(bodyR - bodyL, bodyH), CornerRadius(bodyH / 2.4f), style = Stroke(3f))
        val bw = (bodyR - bodyL) * 0.075f
        val n = bands.size
        // الأشرطة تُوزَّع من اليسار؛ يُترك فراغ قبل شريط التسامح (ما قبل الأخير في 4/5 أو ما قبل الأخيرين في 6)
        val span = (bodyR - bodyL) * 0.78f
        val startX = bodyL + (bodyR - bodyL) * 0.10f
        for (i in 0 until n) {
            val t = if (n == 1) 0f else i.toFloat() / (n - 1)
            // فجوة إضافية قبل التسامح
            val gapIndex = if (n == 6) 4 else n - 1
            val gapShift = if (i >= gapIndex) (bodyR - bodyL) * 0.05f else 0f
            val x = startX + span * t * 0.93f + gapShift
            drawRect(bands[i], Offset(x, cy - bodyH / 2 + 1f), Size(bw, bodyH - 2f))
        }
    }
}
