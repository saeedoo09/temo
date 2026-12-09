package com.temo.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.temo.app.model.Plan
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.hazeChild

sealed interface Screen {
    data class Detail(val id: String) : Screen
    data class Editor(val id: String) : Screen
    data class Export(val id: String) : Screen
    /** A plan just captured (or drawn by hand) that still needs its save details. */
    data class SaveNew(val plan: Plan) : Screen
    data object NewDrawing : Screen
}

class Nav {
    val stack = mutableStateListOf<Screen>()
    var tab by androidx.compose.runtime.mutableIntStateOf(0)
    fun push(s: Screen) { stack += s }
    fun pop() { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
    fun replace(s: Screen) { pop(); push(s) }
    fun home(tab: Int = 0) { stack.clear(); this.tab = tab }
}

@Composable
fun App() {
    val nav = remember { Nav() }
    val c = LocalColors.current
    val haze = remember { HazeState() }
    BackHandler(enabled = nav.stack.isNotEmpty() || nav.tab != 0) {
        if (nav.stack.isNotEmpty()) nav.pop() else nav.tab = 0
    }
    Box(Modifier.fillMaxSize().background(c.bg)) {
        val top = nav.stack.lastOrNull()
        AnimatedContent(
            targetState = top ?: nav.tab,
            transitionSpec = { fadeIn(spring(stiffness = 900f)) togetherWith fadeOut(spring(stiffness = 900f)) },
            label = "screen",
            modifier = Modifier.fillMaxSize().haze(haze),
        ) { s ->
            when (s) {
                0 -> HistoryScreen(nav)
                1 -> CaptureScreen(nav)
                2 -> SettingsScreen()
                is Screen.Detail -> DetailScreen(nav, s.id)
                is Screen.Editor -> EditorScreen(nav, s.id)
                is Screen.Export -> ExportScreen(nav, s.id)
                is Screen.SaveNew -> SaveScreen(nav, s.plan)
                is Screen.NewDrawing -> EditorScreen(nav, null)
                else -> Unit
            }
        }
        if (top == null) {
            GlassTabBar(
                nav.tab, haze,
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 10.dp),
            ) { nav.tab = it }
        }
    }
}

/**
 * Floating tab bar: blurred glass over the content, a thin bright rim on the top edge and a
 * soft inner shading that reads as slight refraction. A pill slides to the chosen tab.
 */
@Composable
fun GlassTabBar(selected: Int, haze: HazeState, modifier: Modifier, onSelect: (Int) -> Unit) {
    val c = LocalColors.current
    val view = LocalView.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val shape = RoundedCornerShape(32.dp)
    val tabs = listOf(
        Triple(TI.History, tr("السجل", "History"), 0),
        Triple(TI.Capture, tr("الالتقاط", "Capture"), 1),
        Triple(TI.Settings, tr("الضبط", "Settings"), 2),
    )
    val pos by animateFloatAsState(selected.toFloat(), spring(dampingRatio = 0.75f, stiffness = 420f), label = "tab")
    Box(
        modifier
            .width(300.dp)
            .height(64.dp)
            .clip(shape)
            .hazeChild(
                state = haze,
                shape = shape,
                style = HazeStyle(
                    backgroundColor = c.bg,
                    tints = listOf(HazeTint(c.glass)),
                    blurRadius = 22.dp,
                    noiseFactor = 0.04f,
                ),
            )
            .border(0.6.dp, Brush.verticalGradient(listOf(c.glassBorder, c.glassBorder.copy(alpha = 0.05f))), shape),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            // Refraction: light gathers along the top and pools at the bottom edge.
            drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (c.dark) 0.06f else 0.35f), Color.Transparent), 0f, size.height * 0.45f))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = if (c.dark) 0.03f else 0.18f)), size.height * 0.7f, size.height))
            val w = (size.width - 12.dp.toPx()) / 3f
            val p = if (rtl) 2f - pos else pos
            val x = 6.dp.toPx() + w * p
            drawRoundRect(
                if (c.dark) Brush.linearGradient(listOf(Color(0x337CC096), Color(0x338FA65A))) else Brush.linearGradient(listOf(Color(0x1F2E7D5B), Color(0x1F2E7D5B))),
                Offset(x, 6.dp.toPx()), Size(w, size.height - 12.dp.toPx()), CornerRadius(26.dp.toPx()),
            )
        }
        Row(Modifier.fillMaxSize().padding(6.dp)) {
            for ((icon, label, i) in tabs) {
                val on = i == selected
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(26.dp))
                        .clickable(remember { MutableInteractionSource() }, null) { haptic(view); onSelect(i) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                ) {
                    Ic(icon, if (on) c.pri else c.mut, 23.dp)
                    Text(label, color = if (on) c.pri else c.mut, fontSize = 11.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
                }
            }
        }
    }
}

