package com.kam3ikaze.electronics.ui

import android.annotation.SuppressLint
import android.graphics.Color as AColor
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import com.kam3ikaze.electronics.data.CATEGORIES
import com.kam3ikaze.electronics.data.LESSONS
import com.kam3ikaze.electronics.data.LEVEL_NAMES
import com.kam3ikaze.electronics.data.Lesson
import com.kam3ikaze.electronics.data.Prefs

@Composable
fun LessonsScreen(prefs: Prefs, doneVersion: Int, onOpen: (Int) -> Unit) {
    var query by remember { mutableStateOf("") }
    val done = remember(doneVersion) { prefs.completed() }
    val q = query.trim()
    val filtered = if (q.isEmpty()) LESSONS else LESSONS.filter {
        it.title.contains(q, true) || it.english.contains(q, true) || it.summary.contains(q, true)
    }
    val last = prefs.lastLesson

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Kam3iKaze", fontSize = 26.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
                Text("منهج الإلكترونيات من الصفر إلى الاحتراف", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Panel {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("تقدّمك في الدروس", fontWeight = FontWeight.Bold)
                        Text("${done.size} / ${LESSONS.size}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                    LinearProgressIndicator(
                        progress = { done.size.toFloat() / LESSONS.size },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                    )
                    val next = LESSONS.firstOrNull { it.number !in done }
                    if (next != null) {
                        val resume = if (last != 0 && last !in done) LESSONS[last - 1] else next
                        Button(onClick = { onOpen(resume.number) }, modifier = Modifier.fillMaxWidth()) {
                            Text((if (done.isEmpty()) "ابدأ: " else "تابع: ") + resume.title)
                        }
                    } else Text("🎉 أنهيت جميع الدروس!", color = MaterialTheme.colorScheme.primary)
                }
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), placeholder = { Text("ابحث عن درس…") },
                )
            }
        }
        if (filtered.isEmpty()) item { Text("لا توجد نتائج.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        CATEGORIES.forEach { cat ->
            val list = filtered.filter { it.categoryId == cat.id }
            if (list.isNotEmpty()) {
                item(key = "h_" + cat.id) {
                    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(cat.icon, fontSize = 20.sp)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(cat.name, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color(cat.colorArgb))
                            Text(cat.description, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                items(list, key = { it.number }) { l -> LessonCard(l, Color(cat.colorArgb), l.number in done) { onOpen(l.number) } }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun LessonCard(l: Lesson, accent: Color, done: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(accent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Text(if (done) "✓" else l.number.toString(), color = accent, fontWeight = FontWeight.Black, fontSize = 17.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(l.icon + " " + l.title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(l.english + " · " + LEVEL_NAMES[l.level], fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(l.summary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LessonViewer(number: Int, prefs: Prefs, onNavigate: (Int) -> Unit, onBack: () -> Unit) {
    val lesson = LESSONS[number - 1]
    val context = LocalContext.current
    val dark = isDark()
    var done by remember(number) { mutableStateOf(number in prefs.completed()) }
    val loader = remember {
        WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .build()
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(onClick = onBack) { Text("→ رجوع") }
            Spacer(Modifier.width(8.dp))
            Text("${lesson.number}. ${lesson.title}", Modifier.weight(1f), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Button(
                onClick = { done = !done; prefs.setCompleted(number, done) },
                colors = if (done) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
            ) { Text(if (done) "✓ مكتمل" else "تم") }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(AColor.TRANSPARENT)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                                loader.shouldInterceptRequest(request.url)

                            override fun onPageFinished(view: WebView, url: String?) {
                                val theme = if (dark) "dark" else "light"
                                view.evaluateJavascript("document.documentElement.setAttribute('data-theme','$theme')", null)
                            }
                        }
                    }
                },
                update = { wv ->
                    val url = "https://appassets.androidplatform.net/assets/" + lesson.assetPath
                    if (wv.tag != url) {
                        wv.tag = url
                        wv.loadUrl(url)
                    }
                },
            )
        }
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val prev = LESSONS.getOrNull(number - 2)
            val next = LESSONS.getOrNull(number)
            OutlinedButton(onClick = { prev?.let { onNavigate(it.number) } }, enabled = prev != null, modifier = Modifier.weight(1f)) {
                Text(if (prev != null) "→ ${prev.title}" else "—", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Button(onClick = { next?.let { onNavigate(it.number) } }, enabled = next != null, modifier = Modifier.weight(1f)) {
                Text(if (next != null) "${next.title} ←" else "—", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
