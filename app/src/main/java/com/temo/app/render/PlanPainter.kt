package com.temo.app.render

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.temo.app.model.Bounds
import com.temo.app.model.Item
import com.temo.app.model.ItemType
import com.temo.app.model.Plan
import com.temo.app.model.V2
import com.temo.app.model.Wall
import com.temo.app.model.bounds
import com.temo.app.model.isInside
import com.temo.app.model.projectT
import com.temo.app.model.lerp
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.min

/** Colours for drawing a plan, as ARGB ints. */
data class PlanColors(
    val wall: Int,
    val door: Int,
    val label: Int,
    val muted: Int,
    val accent: Int,
    val bg: Int,
    val select: Int,
)

/** Maps plan metres to canvas pixels: screen = (p - origin) * scale + offset. */
data class View2(val scale: Float, val ox: Float, val oy: Float, val minX: Float, val minY: Float) {
    fun x(p: V2) = (p.x - minX) * scale + ox
    fun y(p: V2) = (p.y - minY) * scale + oy
    fun toPlan(sx: Float, sy: Float) = V2((sx - ox) / scale + minX, (sy - oy) / scale + minY)

    companion object {
        fun fit(b: Bounds, w: Float, h: Float, pad: Float): View2 {
            val s = min((w - 2 * pad) / b.w.coerceAtLeast(0.1f), (h - 2 * pad) / b.h.coerceAtLeast(0.1f))
            val ox = (w - b.w * s) / 2f
            val oy = (h - b.h * s) / 2f
            return View2(s, ox, oy, b.minX, b.minY)
        }
    }
}

object ShapePaths {
    private val defs = mapOf(
        "square" to "M3 3H17V17H3Z",
        "circle" to "",
        "triangle" to "M10 2.5L18.5 17H1.5Z",
        "diamond" to "M10 1.5L18.5 10L10 18.5L1.5 10Z",
        "hexagon" to "M5.5 2.5H14.5L19 10L14.5 17.5H5.5L1 10Z",
        "pentagon" to "M10 1.8L18.5 8L15.3 18H4.7L1.5 8Z",
    )

    /** The shape in a 20×20 box, centred at (10,10). Only straight lines and the circle are needed. */
    fun unit(shape: String): Path {
        val p = Path()
        if (shape == "circle" || shape !in defs) {
            p.addCircle(10f, 10f, 7.5f, Path.Direction.CW)
            return p
        }
        val tokens = Regex("[MLHVZ]|-?\\d*\\.?\\d+").findAll(defs.getValue(shape)).map { it.value }.toList()
        var i = 0
        var cmd = 'M'
        var cx = 0f
        var cy = 0f
        while (i < tokens.size) {
            val t = tokens[i]
            if (t.length == 1 && t[0].isLetter()) {
                cmd = t[0]; i++
                if (cmd == 'Z') { p.close(); continue }
                continue
            }
            when (cmd) {
                'M' -> { cx = t.toFloat(); cy = tokens[i + 1].toFloat(); p.moveTo(cx, cy); i += 2; cmd = 'L' }
                'L' -> { cx = t.toFloat(); cy = tokens[i + 1].toFloat(); p.lineTo(cx, cy); i += 2 }
                'H' -> { cx = t.toFloat(); p.lineTo(cx, cy); i++ }
                'V' -> { cy = t.toFloat(); p.lineTo(cx, cy); i++ }
                else -> i++
            }
        }
        return p
    }

    /** The shape scaled so it fits a box of [size] pixels centred on (cx, cy). */
    fun at(shape: String, cx: Float, cy: Float, size: Float): Path {
        val p = unit(shape)
        val m = Matrix()
        m.setScale(size / 20f, size / 20f)
        m.postTranslate(cx - size / 2f, cy - size / 2f)
        p.transform(m)
        return p
    }
}

fun fmtM(v: Float, ar: Boolean): String {
    val s = String.format(Locale.US, "%.2f", v)
    return if (ar) "$s م" else "$s m"
}

class PlanPainter(private val density: Float) {
    private val wallP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.SQUARE; strokeJoin = Paint.Join.MITER }
    private val doorP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textP = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT }
    private val shapeP = Paint(Paint.ANTI_ALIAS_FLAG)

    fun dp(v: Float) = v * density

    /**
     * Draws [plan]. [hidden] holds type keys that must not appear. [ui] scales strokes and labels
     * (1 = on screen at [density]); exports pass their own density.
     */
    fun draw(
        c: Canvas,
        plan: Plan,
        v: View2,
        types: List<ItemType>,
        col: PlanColors,
        ar: Boolean,
        hidden: Set<String> = emptySet(),
        showLengths: Boolean = true,
        selWall: Long? = null,
        selItem: Long? = null,
        selNote: Long? = null,
        showVertices: Boolean = false,
        compact: Boolean = false,
    ) {
        val wallW = if (compact) dp(2f) else dp(4f)
        wallP.strokeWidth = wallW
        // Walls, with gaps cut where doors and openings sit.
        for (w in plan.walls) {
            val doors = plan.doors.filter { it.wallId == w.id }.sortedBy { it.t0 }
            var t = 0f
            wallP.color = if (w.id == selWall) col.select else col.wall
            for (d in doors) {
                if (d.t0 > t) seg(c, v, w, t, d.t0)
                t = maxOf(t, d.t1)
            }
            if (t < 1f) seg(c, v, w, t, 1f)
        }
        // Door swings: a thin leaf and a quarter arc. Openings: two short jamb ticks.
        doorP.strokeWidth = if (compact) dp(0.8f) else dp(1.2f)
        doorP.color = col.door
        for (d in plan.doors) {
            val w = plan.walls.firstOrNull { it.id == d.wallId } ?: continue
            val a = lerp(w.a, w.b, d.t0)
            val b = lerp(w.a, w.b, d.t1)
            val ax = v.x(a); val ay = v.y(a); val bx = v.x(b); val by = v.y(b)
            val dx = bx - ax; val dy = by - ay
            if (d.kind == "door") {
                val nx = -dy; val ny = dx
                c.drawLine(ax, ay, ax + nx, ay + ny, doorP)
                val r = kotlin.math.hypot(dx, dy)
                val start = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                doorP.pathEffect = DashPathEffect(floatArrayOf(dp(2f), dp(2f)), 0f)
                c.drawArc(RectF(ax - r, ay - r, ax + r, ay + r), start, 90f, false, doorP)
                doorP.pathEffect = null
            } else {
                val l = kotlin.math.hypot(dx, dy).coerceAtLeast(1f)
                val nx = -dy / l * wallW; val ny = dx / l * wallW
                c.drawLine(ax - nx, ay - ny, ax + nx, ay + ny, doorP)
                c.drawLine(bx - nx, by - ny, bx + nx, by + ny, doorP)
            }
        }
        // Wall lengths along the outside of each wall.
        if (showLengths && !compact) {
            textP.textSize = dp(9.5f)
            textP.color = col.muted
            textP.textAlign = Paint.Align.CENTER
            textP.isUnderlineText = false
            textP.isFakeBoldText = false
            for (w in plan.walls) {
                // Put the length where no item sits on the wall: middle first, then the quarters.
                val near = plan.items.filter { it.type !in hidden && it.side != Item.CEILING && lerp(w.a, w.b, projectT(it.pos, w.a, w.b)).dist(it.pos) < 0.3f }
                    .map { projectT(it.pos, w.a, w.b) }
                val room = 0.9f / w.length.coerceAtLeast(0.1f)
                val tl = listOf(0.5f, 0.3f, 0.7f, 0.2f, 0.8f).maxByOrNull { t -> near.minOfOrNull { kotlin.math.abs(it - t) }?.coerceAtMost(room) ?: room } ?: 0.5f
                val mp = lerp(w.a, w.b, tl)
                val px = v.x(mp)
                val py = v.y(mp)
                val lenPx = w.length * v.scale
                if (lenPx < dp(34f)) continue
                val ang = Math.toDegrees(atan2((v.y(w.b) - v.y(w.a)).toDouble(), (v.x(w.b) - v.x(w.a)).toDouble())).toFloat()
                var a = ang
                if (a > 90f) a -= 180f
                if (a < -90f) a += 180f
                c.save()
                c.translate(px, py)
                c.rotate(a)
                val label = fmtM(w.length, ar)
                val tw = textP.measureText(label)
                fillP.color = col.bg
                fillP.alpha = if (w.id == selWall) 255 else 220
                c.drawRoundRect(RectF(-tw / 2 - dp(3f), -dp(15f), tw / 2 + dp(3f), -dp(4f)), dp(3f), dp(3f), fillP)
                textP.color = if (w.id == selWall) col.select else col.muted
                c.drawText(label, 0f, -dp(6.5f), textP)
                c.restore()
            }
        }
        if (showVertices) {
            fillP.color = col.accent
            for (w in plan.walls) for (p in listOf(w.a, w.b)) c.drawCircle(v.x(p), v.y(p), dp(4.5f), fillP)
        }
        // Notes: section names and free text.
        for (n in if (compact) emptyList() else plan.notes) {
            textP.textSize = dp(n.size) * if (compact) 0.6f else 1f
            textP.color = if (n.id == selNote) col.select else col.label
            textP.textAlign = Paint.Align.CENTER
            textP.isUnderlineText = n.underline
            textP.isFakeBoldText = n.isPlace
            c.drawText(n.text, v.x(n.pos), v.y(n.pos) + textP.textSize / 3f, textP)
        }
        textP.isUnderlineText = false
        textP.isFakeBoldText = false
        // Items last so they sit on top of walls.
        val size = if (compact) dp(8f) else dp(15f)
        for (it in plan.items) {
            if (it.type in hidden) continue
            val t = types.firstOrNull { tp -> tp.key == it.type } ?: continue
            val (cx, cy) = itemCenter(plan, it, v, size * 0.65f)
            drawShape(c, t, cx, cy, size, col.accent, col.bg, sel = it.id == selItem, selColor = col.select)
            if (!compact) {
                textP.textSize = dp(9f)
                textP.isFakeBoldText = true
                textP.color = col.label
                textP.textAlign = Paint.Align.LEFT
                val label = "${t.letter}${it.number}"
                val tw = textP.measureText(label)
                val lx = cx + size * 0.6f
                val ly = cy - size * 0.45f
                fillP.color = col.bg
                fillP.alpha = 200
                c.drawRoundRect(RectF(lx - dp(1.5f), ly - dp(9f), lx + tw + dp(1.5f), ly + dp(2.5f)), dp(2f), dp(2f), fillP)
                c.drawText(label, lx, ly, textP)
                textP.isFakeBoldText = false
            }
        }
    }

    private fun seg(c: Canvas, v: View2, w: Wall, t0: Float, t1: Float) {
        val a = lerp(w.a, w.b, t0)
        val b = lerp(w.a, w.b, t1)
        c.drawLine(v.x(a), v.y(a), v.x(b), v.y(b), wallP)
    }

    /** Where to draw an item: wall items sit just off the wall, on the face they are on. */
    fun itemCenter(plan: Plan, it: Item, v: View2, off: Float): Pair<Float, Float> {
        val x = v.x(it.pos)
        val y = v.y(it.pos)
        if (it.side == Item.CEILING) return x to y
        val w = plan.walls.minByOrNull { w ->
            val t = com.temo.app.model.projectT(it.pos, w.a, w.b)
            lerp(w.a, w.b, t).dist(it.pos)
        } ?: return x to y
        val t = com.temo.app.model.projectT(it.pos, w.a, w.b)
        if (lerp(w.a, w.b, t).dist(it.pos) > 0.3f) return x to y
        val dx = w.b.x - w.a.x
        val dy = w.b.y - w.a.y
        val l = kotlin.math.hypot(dx, dy).coerceAtLeast(1e-4f)
        var nx = -dy / l
        var ny = dx / l
        // Point the normal to the inside or the outside of the closed outline.
        val probe = V2(it.pos.x + nx * 0.2f, it.pos.y + ny * 0.2f)
        val inside = isInsideAny(plan, probe)
        val wantInside = it.side == Item.IN
        if (inside != wantInside) { nx = -nx; ny = -ny }
        return (x + nx * off) to (y + ny * off)
    }

    private fun isInsideAny(plan: Plan, p: V2): Boolean = plan.isInside(p)

    fun drawShape(c: Canvas, t: ItemType, cx: Float, cy: Float, size: Float, color: Int, bg: Int, sel: Boolean = false, selColor: Int = color) {
        val path = ShapePaths.at(t.shape, cx, cy, size)
        if (sel) {
            shapeP.style = Paint.Style.STROKE
            shapeP.strokeWidth = dp(2f)
            shapeP.color = selColor
            shapeP.alpha = 110
            c.drawCircle(cx, cy, size * 0.85f, shapeP)
            shapeP.alpha = 255
        }
        shapeP.style = Paint.Style.FILL
        shapeP.color = if (t.solid) color else bg
        c.drawPath(path, shapeP)
        shapeP.style = Paint.Style.STROKE
        shapeP.strokeWidth = size / 9f
        shapeP.color = color
        c.drawPath(path, shapeP)
    }

    companion object {
        fun fitPlan(plan: Plan, w: Float, h: Float, pad: Float) = View2.fit(plan.bounds(), w, h, pad)
    }
}
