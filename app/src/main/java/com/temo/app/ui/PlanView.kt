package com.temo.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import com.temo.app.data.Repo
import com.temo.app.model.Plan
import com.temo.app.render.PlanColors
import com.temo.app.render.PlanPainter
import com.temo.app.render.View2

fun planColors(c: TemoColors) = PlanColors(
    wall = c.wall.toArgb(),
    door = c.door.toArgb(),
    label = c.ink.toArgb(),
    muted = c.mut.toArgb(),
    accent = c.pri.toArgb(),
    bg = c.card.toArgb(),
    select = (if (c.dark) androidx.compose.ui.graphics.Color(0xFFB8D26A) else androidx.compose.ui.graphics.Color(0xFFD98A1F)).toArgb(),
)

/** Read-only plan. With [zoomable] it pinches and pans; a double tap resets the view. */
@Composable
fun PlanView(
    plan: Plan,
    modifier: Modifier = Modifier,
    hidden: Set<String> = emptySet(),
    compact: Boolean = false,
    zoomable: Boolean = false,
) {
    val c = LocalColors.current
    val ar = LocalAr.current
    val density = LocalDensity.current.density
    val painter = remember(density) { PlanPainter(density) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val types = Repo.settings.types
    val showLengths = Repo.settings.showLengths
    val gestures = if (zoomable) Modifier
        .pointerInput(Unit) {
            detectTransformGestures { centroid, p, z, _ ->
                val nz = (zoom * z).coerceIn(0.5f, 8f)
                val k = nz / zoom
                pan = (pan - centroid) * k + centroid + p
                zoom = nz
            }
        }
        .pointerInput(Unit) { detectTapGestures(onDoubleTap = { zoom = 1f; pan = Offset.Zero }) }
    else Modifier
    Canvas(modifier.then(gestures)) {
        val pad = if (compact) 6f * density else 22f * density
        val base = PlanPainter.fitPlan(plan, size.width, size.height, pad)
        val v = View2(base.scale * zoom, base.ox * zoom + pan.x, base.oy * zoom + pan.y, base.minX, base.minY)
        drawIntoCanvas {
            painter.draw(it.nativeCanvas, plan, v, types, planColors(c), ar, hidden, showLengths = showLengths, compact = compact)
        }
    }
}
