package com.blok.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Bg = Color(0xFF000000)
private val Panel = Color(0xFF0D0D0D)
private val Line = Color(0xFF262626)
private val Ink = Color(0xFFF5F5F5)
private val Accent = Color(0xFFFF4D00)
private val Mono = FontFamily.Monospace

data class AppItem(val label: String, val pkg: String, val cls: String)

sealed interface Screen {
    data object Home : Screen
    data object Drawer : Screen
    data class Pick(val slot: Int) : Screen
}

class MainActivity : ComponentActivity() {

    private var apps by mutableStateOf<List<AppItem>>(emptyList())
    private var screen by mutableStateOf<Screen>(Screen.Home)
    private var now by mutableLongStateOf(System.currentTimeMillis())
    private val slots = mutableStateListOf("", "", "")
    private val prefs by lazy { getSharedPreferences("blok", MODE_PRIVATE) }

    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = reload()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        super.onCreate(savedInstanceState)
        repeat(3) { slots[it] = prefs.getString("s$it", "") ?: "" }

        val f = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(this, pkgReceiver, f, ContextCompat.RECEIVER_NOT_EXPORTED)
        reload()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    now = System.currentTimeMillis()
                    delay(60_000 - now % 60_000 + 50)
                }
            }
        }
        setContent { App() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        screen = Screen.Home
    }

    override fun onDestroy() {
        unregisterReceiver(pkgReceiver)
        super.onDestroy()
    }

    private fun reload() {
        lifecycleScope.launch(Dispatchers.IO) {
            val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val l = packageManager.queryIntentActivities(i, 0).map {
                AppItem(it.loadLabel(packageManager).toString(), it.activityInfo.packageName, it.activityInfo.name)
            }.sortedBy { it.label.lowercase() }
            withContext(Dispatchers.Main) { apps = l }
        }
    }

    private fun go(i: Intent) {
        runCatching {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
        }
    }

    private fun open(a: AppItem) =
        go(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(a.pkg, a.cls))
    @Composable
    private fun App() {
        BackHandler(screen != Screen.Home) { screen = Screen.Home }
        Box(Modifier.fillMaxSize().background(Bg)) {
            when (val s = screen) {
                Screen.Home -> Home()
                Screen.Drawer -> Drawer(null)
                is Screen.Pick -> Drawer(s.slot)
            }
        }
    }

    @Composable
    private fun Home() {
        val clock = remember(now) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now)) }
        val date = remember(now) {
            SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date(now)).uppercase()
        }
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(8.dp)
                .pointerInput(Unit) {
                    var d = 0f
                    detectVerticalDragGestures(
                        onDragStart = { d = 0f },
                        onDragEnd = { if (d < -150f) screen = Screen.Drawer },
                        onVerticalDrag = { _, dy -> d += dy }
                    )
                },
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Block(Modifier.weight(1f).fillMaxWidth()) {
                Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    T("БЛОК // 00", 11.sp, Accent)
                    Column {
                        T(clock, 72.sp, Ink, FontWeight.Bold)
                        T(date, 13.sp, Ink.copy(alpha = .5f))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().height(88.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Cell("01", "ТЕЛЕФОН") { go(Intent(Intent.ACTION_DIAL)) }
                Cell("02", "БРАУЗЕР") { go(Intent(Intent.ACTION_VIEW, Uri.parse("https://google.com"))) }
            }
            Row(Modifier.fillMaxWidth().height(88.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Cell("03", "КАМЕРА") { go(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) }
                Cell("04", "ВСЕ ПРИЛОЖЕНИЯ", accent = true) { screen = Screen.Drawer }
            }
            Row(Modifier.fillMaxWidth().height(88.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) { i ->
                    val app = apps.firstOrNull { it.pkg == slots[i] }
                    Cell(
                        "0${i + 5}", app?.label?.uppercase() ?: "+ СЛОТ",
                        onLong = { screen = Screen.Pick(i) }
                    ) { if (app != null) open(app) else screen = Screen.Pick(i) }
                }
            }
        }
    }

    @Composable
    private fun Drawer(pickSlot: Int?) {
        var q by remember { mutableStateOf("") }
        val list = remember(q, apps) {
            val t = q.trim()
            if (t.isEmpty()) apps else apps.filter { it.label.contains(t, true) }
        }
        fun choose(a: AppItem) {
            if (pickSlot == null) open(a) else {
                slots[pickSlot] = a.pkg
                prefs.edit().putString("s$pickSlot", a.pkg).apply()
                screen = Screen.Home
            }
        }
        Column(
            Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Block(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    T(">", 16.sp, Accent, FontWeight.Bold)
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        BasicTextField(
                            value = q, onValueChange = { q = it }, singleLine = true,
                            textStyle = TextStyle(color = Ink, fontSize = 16.sp, fontFamily = Mono),
                            cursorBrush = SolidColor(Accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { list.firstOrNull()?.let { choose(it) } }),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (q.isEmpty()) T(if (pickSlot == null) "ПОИСК" else "ВЫБЕРИ ПРИЛОЖЕНИЕ", 16.sp, Ink.copy(alpha = .4f))
                    }
                    T("${list.size}", 12.sp, Accent)
                }
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(list, key = { it.pkg + it.cls }) { a ->
                    Block(Modifier.fillMaxWidth(), onClick = { choose(a) }) {
                        Box(Modifier.padding(horizontal = 14.dp, vertical = 14.dp)) { T(a.label, 15.sp) }
                    }
                }
            }
        }
    }
}

@Composable
private fun T(s: String, size: TextUnit = 14.sp, color: Color = Ink, weight: FontWeight = FontWeight.Normal) =
    BasicText(
        s,
        style = TextStyle(color = color, fontSize = size, fontFamily = Mono, fontWeight = weight),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )

@Composable
private fun RowScope.Cell(
    n: String, label: String, accent: Boolean = false,
    onLong: (() -> Unit)? = null, onClick: () -> Unit
) {
    Block(Modifier.weight(1f).fillMaxHeight(), if (accent) Accent else Panel, onLong, onClick) {
        Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.SpaceBetween) {
            T(n, 11.sp, if (accent) Bg else Accent)
            T(label, 12.sp, if (accent) Bg else Ink, FontWeight.Bold)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Block(
    modifier: Modifier = Modifier,
    fill: Color = Panel,
    onLong: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "press"
    )
    LaunchedEffect(pressed) { if (pressed) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }

    var m = modifier
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .background(fill)
        .border(1.dp, if (fill == Accent) Accent else Line)
    if (onClick != null) {
        m = m.combinedClickable(
            interactionSource = src, indication = null,
            onLongClick = onLong?.let { l -> { haptic.performHapticFeedback(HapticFeedbackType.LongPress); l() } },
            onClick = onClick
        )
    }
    Box(m, content = content)
}
