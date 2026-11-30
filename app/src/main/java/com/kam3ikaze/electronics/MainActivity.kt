package com.kam3ikaze.electronics

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.kam3ikaze.electronics.data.Prefs
import com.kam3ikaze.electronics.ui.CircuitScreen
import com.kam3ikaze.electronics.ui.KazeTheme
import com.kam3ikaze.electronics.ui.LessonViewer
import com.kam3ikaze.electronics.ui.LessonsScreen
import com.kam3ikaze.electronics.ui.PcbScreen
import com.kam3ikaze.electronics.ui.ResistorScreen
import com.kam3ikaze.electronics.ui.SimulatorsScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KazeTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    App()
                }
            }
        }
    }
}

private data class Tab(val icon: String, val label: String)

private val TABS = listOf(
    Tab("📚", "الدروس"),
    Tab("🎨", "المقاومة"),
    Tab("🧪", "المحاكيات"),
    Tab("🔌", "الدوائر"),
    Tab("🟩", "PCB"),
)

@Composable
fun App() {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var openLesson by rememberSaveable { mutableIntStateOf(0) }   // 0 = لا يوجد درس مفتوح
    var doneVersion by remember { mutableStateOf(0) }              // لتحديث علامات الإنجاز

    if (openLesson != 0) {
        BackHandler { openLesson = 0 }
        LessonViewer(
            number = openLesson,
            prefs = prefs,
            onNavigate = { openLesson = it },
            onBack = { openLesson = 0; doneVersion++ },
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                TABS.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Text(t.icon, fontSize = 20.sp) },
                        label = { Text(t.label, fontSize = 11.sp) },
                    )
                }
            }
        },
    ) { inner ->
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(inner)) {
            when (tab) {
                0 -> LessonsScreen(prefs, doneVersion) { openLesson = it; prefs.lastLesson = it }
                1 -> ResistorScreen()
                2 -> SimulatorsScreen()
                3 -> CircuitScreen(prefs)
                else -> PcbScreen(prefs)
            }
        }
    }
}
