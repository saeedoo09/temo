package com.temo.app.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.temo.app.data.Repo
import com.temo.app.model.ItemType
import com.temo.app.render.PlanPainter

fun haptic(view: android.view.View) {
    if (Repo.settings.haptics) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
}

/** iOS 7 style switch: white knob with a soft shadow, track fills with the brand colour. */
@Composable
fun IosSwitch(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val c = LocalColors.current
    val view = LocalView.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val t by animateFloatAsState(if (checked) 1f else 0f, spring(dampingRatio = 0.72f, stiffness = 520f), label = "sw")
    Box(
        modifier
            .size(51.dp, 31.dp)
            .clip(CircleShape)
            .background(c.swOff)
            .clickable(remember { MutableInteractionSource() }, null) { haptic(view); onChange(!checked) },
    ) {
        Canvas(Modifier.size(51.dp, 31.dp)) {
            // Fill grows from the centre, as on iOS 7.
            drawRoundRect(c.on, alpha = t, cornerRadius = CornerRadius(size.height / 2))
            val r = 13.5.dp.toPx()
            val pad = 2.dp.toPx()
            val x0 = pad + r
            val x1 = size.width - pad - r
            val pos = if (rtl) 1f - t else t
            val cx = x0 + (x1 - x0) * pos
            drawCircle(Color.Black.copy(alpha = 0.10f), r + 0.6f, Offset(cx, size.height / 2 + 1.6f))
            drawCircle(Color.White, r, Offset(cx, size.height / 2))
            drawCircle(Color.Black.copy(alpha = 0.06f), r, Offset(cx, size.height / 2), style = Stroke(0.6f))
        }
    }
}

/**
 * Apple-style slider. While dragging, the knob grows into a clear glass lens that magnifies
 * the track under it.
 */
@Composable
fun LensSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    step: Float = 0f,
) {
    val c = LocalColors.current
    val view = LocalView.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var dragging by remember { mutableStateOf(false) }
    val lens by animateFloatAsState(if (dragging) 1f else 0f, tween(180), label = "lens")
    var widthPx by remember { mutableStateOf(1f) }
    fun setFromX(x: Float, knobR: Float) {
        val usable = (widthPx - 2 * knobR).coerceAtLeast(1f)
        var f = ((x - knobR) / usable).coerceIn(0f, 1f)
        if (rtl) f = 1f - f
        var v = range.start + f * (range.endInclusive - range.start)
        if (step > 0f) v = (Math.round((v - range.start) / step) * step + range.start)
        v = v.coerceIn(range.start, range.endInclusive)
        if (v != value) { if (step > 0f) haptic(view); onChange(v) }
    }
    val density = LocalDensity.current
    val knobR = with(density) { 14.dp.toPx() }
    Canvas(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .pointerInput(range, step, rtl) {
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true; setFromX(it.x, knobR) },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false },
                ) { ch, _ -> setFromX(ch.position.x, knobR) }
            }
            .pointerInput(range, step, rtl) { detectTapGestures { setFromX(it.x, knobR) } },
    ) {
        widthPx = size.width
        val cy = size.height / 2
        val trackH = 4.dp.toPx()
        var f = (value - range.start) / (range.endInclusive - range.start)
        if (rtl) f = 1f - f
        val cx = knobR + (size.width - 2 * knobR) * f
        fun track() {
            drawRoundRect(c.swOff, Offset(0f, cy - trackH / 2), Size(size.width, trackH), CornerRadius(trackH))
            if (rtl) drawRoundRect(c.on, Offset(cx, cy - trackH / 2), Size(size.width - cx, trackH), CornerRadius(trackH))
            else drawRoundRect(c.on, Offset(0f, cy - trackH / 2), Size(cx, trackH), CornerRadius(trackH))
        }
        track()
        val r = knobR * (1f + 0.55f * lens)
        // Solid knob fades out as the lens fades in.
        drawCircle(Color.Black.copy(alpha = 0.12f * (1 - lens) + 0.05f), r + 1f, Offset(cx, cy + 1.5f))
        drawCircle(Color.White.copy(alpha = 1f - 0.82f * lens), r, Offset(cx, cy))
        if (lens > 0.01f) {
            val circle = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(cx, cy), r)) }
            clipPath(circle) {
                scale(1f + 0.7f * lens, pivot = Offset(cx, cy)) { track() }
                // A light highlight across the top: the glass edge catching light.
                drawCircle(
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f * lens), Color.Transparent), cy - r, cy),
                    r, Offset(cx, cy),
                )
            }
            drawCircle(Color.White.copy(alpha = 0.9f * lens), r, Offset(cx, cy), style = Stroke(1.2.dp.toPx()))
            drawCircle(Color.Black.copy(alpha = 0.10f * lens), r + 1.2.dp.toPx(), Offset(cx, cy), style = Stroke(0.8.dp.toPx()))
        }
    }
}

@Composable
fun TCard(modifier: Modifier = Modifier, pad: Dp = 0.dp, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalColors.current
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(c.card)
            .border(0.5.dp, c.line, RoundedCornerShape(18.dp))
            .padding(pad),
        content = content,
    )
}

@Composable
fun SectionTitle(text: String) {
    val c = LocalColors.current
    Text(text, color = c.mut, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 6.dp, top = 18.dp, bottom = 8.dp, end = 6.dp))
}

@Composable
fun RowDivider() {
    val c = LocalColors.current
    Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(0.5.dp).background(c.line))
}

/** A settings row: title (+ optional subtitle) on one side, a control on the other. */
@Composable
fun SetRow(title: String, sub: String? = null, onClick: (() -> Unit)? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    val c = LocalColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.ink, fontSize = 16.sp)
            if (sub != null) Text(sub, color = c.mut, fontSize = 12.5.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(12.dp))
        trailing()
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val c = LocalColors.current
    Row(
        modifier
            .height(50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (enabled) c.on else SolidColor(c.swOff))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Ic(icon, if (enabled) c.onPri else c.mut, 20.dp); Spacer(Modifier.width(8.dp)) }
        Text(text, color = if (enabled) c.onPri else c.mut, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun SoftButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector?, modifier: Modifier = Modifier, danger: Boolean = false, onClick: () -> Unit) {
    val c = LocalColors.current
    val fg = if (danger) c.danger else c.pri
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(c.card)
            .border(0.5.dp, c.line, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null) Ic(icon, fg, 22.dp)
        Text(text, color = fg, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
fun CircleBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier, tint: Color? = null, bg: Color? = null, onClick: () -> Unit) {
    val c = LocalColors.current
    Box(
        modifier.size(40.dp).clip(CircleShape).background(bg ?: c.card).border(0.5.dp, c.line, CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Ic(icon, tint ?: c.ink, 21.dp, Modifier.mirrorIfRtl(icon)) }
}

/** Arrows flip in right-to-left layouts. */
@Composable
fun Modifier.mirrorIfRtl(icon: androidx.compose.ui.graphics.vector.ImageVector): Modifier {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return if (rtl && (icon === TI.Back || icon === TI.Chevron)) this.graphicsLayer { scaleX = -1f } else this
}

/** Segmented control: the chosen segment takes the brand fill. */
@Composable
fun Segmented(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val c = LocalColors.current
    Row(
        modifier.height(36.dp).clip(RoundedCornerShape(10.dp)).background(c.sec).border(0.5.dp, c.line, RoundedCornerShape(10.dp)).padding(2.dp),
    ) {
        options.forEachIndexed { i, s ->
            val on = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .height(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (on) c.on else SolidColor(Color.Transparent))
                    .clickable { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(s, color = if (on) c.onPri else c.ink, fontSize = 13.5.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun TField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, numeric: Boolean = false, single: Boolean = true, leading: androidx.compose.ui.graphics.vector.ImageVector? = null) {
    val c = LocalColors.current
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.sec)
            .border(0.5.dp, c.line, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) { Ic(leading, c.mut, 19.dp); Spacer(Modifier.width(8.dp)) }
       Box(Modifier.weight(1f)) {
        if (value.isEmpty()) Text(placeholder, color = c.mut, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicTextField(
            value, onChange,
            textStyle = TextStyle(color = c.ink, fontSize = 16.sp),
            singleLine = single,
            cursorBrush = SolidColor(c.pri),
            keyboardOptions = if (numeric) KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal) else KeyboardOptions.Default,
            modifier = Modifier.fillMaxWidth(),
        )
       }
      }
    }
}

/** One item type drawn as its geometric shape. */
@Composable
fun ShapeGlyph(t: ItemType, size: Dp = 22.dp, color: Color? = null) {
    val c = LocalColors.current
    val col = color ?: c.pri
    val density = LocalDensity.current.density
    Canvas(Modifier.size(size)) {
        drawIntoCanvas {
            PlanPainter(density).drawShape(it.nativeCanvas, t, this.size.width / 2, this.size.height / 2, this.size.minDimension * 0.92f, col.toArgb(), c.card.toArgb())
        }
    }
}

@Composable
fun Chip(text: String, modifier: Modifier = Modifier, leading: @Composable (() -> Unit)? = null) {
    val c = LocalColors.current
    Row(
        modifier.clip(RoundedCornerShape(8.dp)).background(c.sec).padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { leading(); Spacer(Modifier.width(4.dp)) }
        Text(text, color = c.ink, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
fun Header(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    val c = LocalColors.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) { CircleBtn(TI.Back, onClick = onBack); Spacer(Modifier.width(10.dp)) }
        Text(title, color = c.ink, fontSize = if (onBack == null) 32.sp else 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = actions)
    }
}

@Composable
fun Checkbox(checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val c = LocalColors.current
    Box(
        Modifier
            .size(24.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (checked) c.on else SolidColor(Color.Transparent))
            .border(if (checked) 0.dp else 1.5.dp, if (checked) Color.Transparent else c.mut.copy(alpha = if (enabled) 0.6f else 0.25f), RoundedCornerShape(7.dp))
            .clickable(enabled = enabled) { onChange(!checked) },
        contentAlignment = Alignment.Center,
    ) { if (checked) Ic(TI.Check, c.onPri, 17.dp) }
}

fun typeName(key: String, ar: Boolean): String = when (key) {
    "L" -> if (ar) "مصيدة ضوئية" else "Light trap"
    "F" -> if (ar) "مصيدة بيولوجية" else "Biological trap"
    "B" -> if (ar) "محطة طُعم" else "Bait station"
    "G" -> if (ar) "لاصق سقف" else "Ceiling glue board"
    else -> key
}

fun sideName(side: String, ar: Boolean): String = when (side) {
    "in" -> if (ar) "داخلي" else "Inside"
    "out" -> if (ar) "خارجي" else "Outside"
    else -> if (ar) "سقف" else "Ceiling"
}
