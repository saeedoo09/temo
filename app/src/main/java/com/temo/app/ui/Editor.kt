package com.temo.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.temo.app.data.Repo
import com.temo.app.model.Bounds
import com.temo.app.model.Door
import com.temo.app.model.Item
import com.temo.app.model.Note
import com.temo.app.model.Plan
import com.temo.app.model.TypeKeys
import com.temo.app.model.V2
import com.temo.app.model.Wall
import com.temo.app.model.bounds
import com.temo.app.model.isInside
import com.temo.app.model.lerp
import com.temo.app.model.moveVertex
import com.temo.app.model.nearestWall
import com.temo.app.model.newId
import com.temo.app.model.nextNumber
import com.temo.app.model.projectT
import com.temo.app.model.snapAxis
import com.temo.app.model.snapToVertex
import com.temo.app.model.vertices
import com.temo.app.render.PlanPainter
import com.temo.app.render.View2
import com.temo.app.render.fmtM
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

private enum class Tool { Select, Wall, Door, Opening, Item, Text }

private sealed interface Sel {
    data class W(val id: Long) : Sel
    data class I(val id: Long) : Sel
    data class N(val id: Long) : Sel
    data class D(val id: Long) : Sel
}

/** Edits a saved survey, or (id == null) draws a new one by hand. */
@Composable
fun EditorScreen(nav: Nav, id: String?) {
    val c = LocalColors.current
    val ar = LocalAr.current
    val view = LocalView.current
    val project = id?.let { Repo.get(it) }
    val initial = remember { project?.plan ?: Plan() }
    var plan by remember { mutableStateOf(initial) }
    val undo = remember { mutableStateListOf<Plan>() }
    val redo = remember { mutableStateListOf<Plan>() }
    var tool by remember { mutableStateOf(if (initial.walls.isEmpty()) Tool.Wall else Tool.Select) }
    var sel by remember { mutableStateOf<Sel?>(null) }
    var itemType by remember { mutableStateOf("L") }
    var chainLast by remember { mutableStateOf<V2?>(null) }
    var chainFirst by remember { mutableStateOf<V2?>(null) }
    var noteEdit by remember { mutableStateOf<Note?>(null) }
    var lengthEdit by remember { mutableStateOf<Wall?>(null) }
    var numberEdit by remember { mutableStateOf<Item?>(null) }
    var confirmLeave by remember { mutableStateOf(false) }
    var zoom by remember { mutableStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var base by remember { mutableStateOf<View2?>(null) }
    val density = LocalDensity.current.density
    val painter = remember(density) { PlanPainter(density) }
    val slop = LocalViewConfiguration.current.touchSlop
    val snap90 = Repo.settings.snap90

    fun commit(p: Plan) { undo += plan; if (undo.size > 100) undo.removeAt(0); redo.clear(); plan = p }
    fun cur(): View2 { val b = base!!; return View2(b.scale * zoom, b.ox * zoom + pan.x, b.oy * zoom + pan.y, b.minX, b.minY) }
    fun tolM(px: Float = 22f) = px * density / cur().scale
    val dirty = plan != initial
    fun leave() { if (dirty) confirmLeave = true else nav.pop() }
    androidx.activity.compose.BackHandler { leave() }

    fun save() {
        if (project != null) {
            Repo.save(project.copy(plan = plan, updatedAt = System.currentTimeMillis()))
            nav.pop()
        } else nav.replace(Screen.SaveNew(plan))
    }

    fun hit(p: V2): Sel? {
        val t = tolM()
        plan.items.minByOrNull { it.pos.dist(p) }?.takeIf { it.pos.dist(p) < t * 1.2f }?.let { return Sel.I(it.id) }
        plan.notes.minByOrNull { it.pos.dist(p) }?.takeIf { it.pos.dist(p) < t * 1.6f }?.let { return Sel.N(it.id) }
        for (d in plan.doors) {
            val w = plan.walls.firstOrNull { it.id == d.wallId } ?: continue
            if (lerp(w.a, w.b, (d.t0 + d.t1) / 2).dist(p) < t) return Sel.D(d.id)
        }
        plan.nearestWall(p)?.takeIf { it.dist < t }?.let { return Sel.W(it.wall.id) }
        return null
    }

    fun placePoint(raw: V2): V2 {
        val verts = plan.vertices()
        var p = snapToVertex(raw, verts, tolM(16f))
        if (p == raw && snap90) {
            val last = chainLast
            if (last != null) {
                val d = p - last
                if (abs(d.x) > 1e-3 && abs(d.y / d.x) < 0.14f) p = V2(p.x, last.y)
                else if (abs(d.y) > 1e-3 && abs(d.x / d.y) < 0.14f) p = V2(last.x, p.y)
            }
            p = snapAxis(p, verts, tolM(8f))
        }
        return V2(Math.round(p.x * 100) / 100f, Math.round(p.y * 100) / 100f)
    }

    fun onTap(s: Offset) {
        val p = cur().toPlan(s.x, s.y)
        when (tool) {
            Tool.Select -> sel = hit(p)
            Tool.Wall -> {
                val q = placePoint(p)
                val last = chainLast
                if (last == null) { chainLast = q; chainFirst = q }
                else if (q.dist(last) > 0.05f) {
                    commit(plan.copy(walls = plan.walls + Wall(newId(), last, q)))
                    val first = chainFirst
                    if (first != null && q.dist(first) < 0.03f) { chainLast = null; chainFirst = null } else chainLast = q
                }
                haptic(view)
            }
            Tool.Door, Tool.Opening -> {
                val h = plan.nearestWall(p)?.takeIf { it.dist < tolM(30f) } ?: return
                val width = if (tool == Tool.Door) 0.9f else 1.2f
                val half = (width / h.wall.length / 2f).coerceAtMost(0.5f)
                val mid = h.t.coerceIn(half, 1f - half)
                commit(plan.copy(doors = plan.doors + Door(newId(), h.wall.id, mid - half, mid + half, if (tool == Tool.Door) Door.KIND_DOOR else Door.KIND_OPENING)))
                haptic(view)
            }
            Tool.Item -> {
                val n = plan.nextNumber(itemType)
                val item = if (itemType == "G") Item(newId(), "G", n, p, Item.CEILING) else {
                    val h = plan.nearestWall(p)?.takeIf { it.dist < tolM(40f) }
                    val side = if (plan.isInside(p)) Item.IN else Item.OUT
                    Item(newId(), itemType, n, h?.point ?: p, side)
                }
                commit(plan.copy(items = plan.items + item))
                sel = Sel.I(item.id)
                haptic(view)
            }
            Tool.Text -> noteEdit = Note(0L, "", p, 13f, true, true)
        }
    }

    // Drag state
    var dragSel by remember { mutableStateOf<Sel?>(null) }
    var dragVertex by remember { mutableStateOf<V2?>(null) }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleBtn(TI.Close) { leave() }
            Spacer(Modifier.width(10.dp))
            Text(project?.name ?: tr("رسم جديد", "New drawing"), color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            CircleBtn(TI.Undo, tint = if (undo.isEmpty()) c.mut.copy(alpha = 0.4f) else c.ink) {
                if (undo.isNotEmpty()) { redo += plan; plan = undo.removeAt(undo.lastIndex); sel = null }
            }
            Spacer(Modifier.width(8.dp))
            CircleBtn(TI.Redo, tint = if (redo.isEmpty()) c.mut.copy(alpha = 0.4f) else c.ink) {
                if (redo.isNotEmpty()) { undo += plan; plan = redo.removeAt(redo.lastIndex); sel = null }
            }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(c.on).clickable { save() }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                Text(tr("حفظ", "Save"), color = c.onPri, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        // Canvas
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(18.dp)).background(c.card).border(0.5.dp, c.line, RoundedCornerShape(18.dp))) {
            Canvas(
                Modifier.fillMaxSize().pointerInput(tool, itemType, snap90) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val start = down.position
                        var multi = false
                        var dragging = false
                        val p0 = cur().toPlan(start.x, start.y)
                        val target = if (tool == Tool.Select) {
                            val vt = plan.vertices().minByOrNull { it.dist(p0) }?.takeIf { it.dist(p0) < tolM(20f) }
                            if (vt != null) null.also { dragVertex = vt } else { dragVertex = null; hit(p0).takeIf { it is Sel.I || it is Sel.N } }
                        } else { dragVertex = null; null }
                        var last = start
                        while (true) {
                            val ev = awaitPointerEvent()
                            val pressed = ev.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2) {
                                multi = true
                                val z = ev.calculateZoom()
                                val pn = ev.calculatePan()
                                val cen = ev.calculateCentroid()
                                val nz = (zoom * z).coerceIn(0.3f, 12f)
                                val k = nz / zoom
                                pan = (pan - cen) * k + cen + pn
                                zoom = nz
                                ev.changes.forEach { it.consume() }
                                continue
                            }
                            if (multi) continue
                            val pos = pressed[0].position
                            if (!dragging && (pos - start).getDistance() > slop) {
                                dragging = true
                                if (dragVertex != null || target != null) { undo += plan; redo.clear() }
                                dragSel = target
                            }
                            if (dragging) {
                                val pp = cur().toPlan(pos.x, pos.y)
                                val dv = dragVertex
                                when {
                                    dv != null -> {
                                        var np = pp
                                        if (snap90) np = snapAxis(np, plan.vertices().filter { it.dist(dv) > 0.02f }, tolM(10f))
                                        np = V2(Math.round(np.x * 100) / 100f, Math.round(np.y * 100) / 100f)
                                        plan = plan.moveVertex(dv, np)
                                        dragVertex = np
                                    }
                                    target is Sel.I -> plan = plan.copy(items = plan.items.map { if (it.id == target.id) {
                                        if (it.side == Item.CEILING) it.copy(pos = pp) else {
                                            val h = plan.nearestWall(pp)?.takeIf { w -> w.dist < tolM(30f) }
                                            it.copy(pos = h?.point ?: pp)
                                        }
                                    } else it })
                                    target is Sel.N -> plan = plan.copy(notes = plan.notes.map { if (it.id == target.id) it.copy(pos = pp) else it })
                                    else -> pan += pos - last
                                }
                                pressed[0].consume()
                            }
                            last = pos
                        }
                        if (!multi && !dragging) onTap(start)
                        if (dragging && target != null) sel = target
                        dragVertex = null
                        dragSel = null
                    }
                },
            ) {
                if (base == null) {
                    val b = if (initial.walls.isEmpty()) Bounds(0f, 0f, 10f, 10f) else initial.bounds()
                    base = View2.fit(b, size.width, size.height, 28f * density)
                }
                val v = cur()
                // 1 m grid, every 5 m a little stronger.
                val tl = v.toPlan(0f, 0f)
                val br = v.toPlan(size.width, size.height)
                if (v.scale > 6f * density) {
                    var gx = floor(tl.x)
                    while (gx <= br.x) {
                        val x = v.x(V2(gx, 0f))
                        drawLine(c.line.copy(alpha = if (gx.toInt() % 5 == 0) 0.16f else 0.07f), Offset(x, 0f), Offset(x, size.height), 1f)
                        gx += 1f
                    }
                    var gy = floor(tl.y)
                    while (gy <= br.y) {
                        val y = v.y(V2(0f, gy))
                        drawLine(c.line.copy(alpha = if (gy.toInt() % 5 == 0) 0.16f else 0.07f), Offset(0f, y), Offset(size.width, y), 1f)
                        gy += 1f
                    }
                }
                val s = sel
                drawIntoCanvas {
                    painter.draw(
                        it.nativeCanvas, plan, v, Repo.settings.types, planColors(c), ar,
                        showLengths = true,
                        selWall = (s as? Sel.W)?.id, selItem = (s as? Sel.I)?.id, selNote = (s as? Sel.N)?.id,
                        showVertices = tool == Tool.Select || tool == Tool.Wall,
                    )
                }
                (s as? Sel.D)?.let { d ->
                    val door = plan.doors.firstOrNull { it.id == d.id }
                    val w = door?.let { dd -> plan.walls.firstOrNull { it.id == dd.wallId } }
                    if (door != null && w != null) {
                        val a = lerp(w.a, w.b, door.t0); val b = lerp(w.a, w.b, door.t1)
                        drawLine(Color(planColors(c).select), Offset(v.x(a), v.y(a)), Offset(v.x(b), v.y(b)), 6f * density)
                    }
                }
                chainLast?.let { l ->
                    drawCircle(c.pri, 7f * density, Offset(v.x(l), v.y(l)))
                    drawCircle(c.card, 3f * density, Offset(v.x(l), v.y(l)))
                    chainFirst?.takeIf { it != l }?.let { f ->
                        drawLine(c.pri.copy(alpha = 0.5f), Offset(v.x(l), v.y(l)), Offset(v.x(f), v.y(f)), 1.5f * density, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f * density, 5f * density)))
                    }
                }
            }
            val hint = when (tool) {
                Tool.Select -> tr("المس عنصر لتحديده. اسحب ركن أو عنصر لتحريكه. صباعين للتكبير.", "Tap to select. Drag a corner or item to move it. Two fingers to zoom.")
                Tool.Wall -> if (chainLast == null) tr("المس لبداية الحائط", "Tap to start a wall") else tr("المس للركن اللي بعده. المس أول نقطة للقفل.", "Tap the next corner. Tap the first point to close.")
                Tool.Door -> tr("المس حائط لإضافة باب", "Tap a wall to add a door")
                Tool.Opening -> tr("المس حائط لإضافة فتحة", "Tap a wall to add an opening")
                Tool.Item -> if (itemType == "G") tr("المس أي مكان في السقف", "Tap anywhere on the ceiling") else tr("المس جنب الحائط، من جوه أو من بره", "Tap beside a wall, inside or outside")
                Tool.Text -> tr("المس مكان النص", "Tap where the text goes")
            }
            Text(
                hint, color = c.mut, fontSize = 12.sp, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.TopCenter).padding(10.dp).clip(RoundedCornerShape(10.dp)).background(c.card.copy(alpha = 0.9f)).padding(horizontal = 10.dp, vertical = 5.dp),
            )
            if (tool == Tool.Wall && chainLast != null) {
                Box(
                    Modifier.align(Alignment.BottomCenter).padding(12.dp).clip(RoundedCornerShape(18.dp)).background(c.on).clickable { chainLast = null; chainFirst = null }.padding(horizontal = 18.dp, vertical = 9.dp),
                ) { Text(tr("إنهاء الحائط", "Finish wall"), color = c.onPri, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
        // Context panel
        val s = sel
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            when {
                tool == Tool.Item -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (k in TypeKeys) {
                        val t = Repo.settings.type(k)
                        val on = k == itemType
                        Row(
                            Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(12.dp))
                                .background(if (on) c.on else SolidColor(c.card))
                                .border(0.5.dp, c.line, RoundedCornerShape(12.dp))
                                .clickable { itemType = k },
                            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ShapeGlyph(t, 16.dp, if (on) c.onPri else c.pri)
                            Spacer(Modifier.width(6.dp))
                            Text("${t.letter}${plan.nextNumber(k)}", color = if (on) c.onPri else c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                s is Sel.W -> plan.walls.firstOrNull { it.id == s.id }?.let { w ->
                    ContextBar(fmtM(w.length, ar)) {
                        ContextAction(TI.Ruler, tr("الطول", "Length")) { lengthEdit = w }
                        ContextAction(TI.Corner, tr("تقسيم", "Split")) {
                            val m = lerp(w.a, w.b, 0.5f)
                            val w1 = Wall(newId(), w.a, m); val w2 = Wall(newId(), m, w.b)
                            commit(plan.copy(walls = plan.walls.flatMap { if (it.id == w.id) listOf(w1, w2) else listOf(it) },
                                doors = plan.doors.map { d -> if (d.wallId != w.id) d else if (d.t1 <= 0.5f) d.copy(wallId = w1.id, t0 = d.t0 * 2, t1 = d.t1 * 2) else if (d.t0 >= 0.5f) d.copy(wallId = w2.id, t0 = d.t0 * 2 - 1, t1 = d.t1 * 2 - 1) else d.copy(wallId = w1.id, t0 = d.t0 * 2, t1 = 1f) }))
                            sel = null
                        }
                        ContextAction(TI.Trash, tr("حذف", "Delete"), danger = true) {
                            commit(plan.copy(walls = plan.walls.filter { it.id != w.id }, doors = plan.doors.filter { it.wallId != w.id })); sel = null
                        }
                    }
                }
                s is Sel.I -> plan.items.firstOrNull { it.id == s.id }?.let { it0 ->
                    val t = Repo.settings.type(it0.type)
                    ContextBar("${t.letter}${it0.number} · ${sideName(it0.side, ar)}") {
                        if (it0.side != Item.CEILING) ContextAction(TI.Layers, if (it0.side == Item.IN) tr("خارجي", "Outside") else tr("داخلي", "Inside")) {
                            commit(plan.copy(items = plan.items.map { x -> if (x.id == it0.id) x.copy(side = if (x.side == Item.IN) Item.OUT else Item.IN) else x }))
                        }
                        ContextAction(TI.Edit, tr("الرقم", "Number")) { numberEdit = it0 }
                        ContextAction(TI.Trash, tr("حذف", "Delete"), danger = true) {
                            commit(plan.copy(items = plan.items.filter { x -> x.id != it0.id })); sel = null
                        }
                    }
                }
                s is Sel.N -> plan.notes.firstOrNull { it.id == s.id }?.let { n ->
                    ContextBar(n.text) {
                        ContextAction(TI.Edit, tr("تعديل", "Edit")) { noteEdit = n }
                        ContextAction(TI.Trash, tr("حذف", "Delete"), danger = true) { commit(plan.copy(notes = plan.notes.filter { it.id != n.id })); sel = null }
                    }
                }
                s is Sel.D -> plan.doors.firstOrNull { it.id == s.id }?.let { d ->
                    val w = plan.walls.firstOrNull { it.id == d.wallId }
                    ContextBar((if (d.kind == Door.KIND_DOOR) tr("باب", "Door") else tr("فتحة", "Opening")) + (w?.let { " · " + fmtM((d.t1 - d.t0) * it.length, ar) } ?: "")) {
                        ContextAction(TI.Trash, tr("حذف", "Delete"), danger = true) { commit(plan.copy(doors = plan.doors.filter { it.id != d.id })); sel = null }
                    }
                }
                else -> Spacer(Modifier.height(0.dp))
            }
        }
        // Tools
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val tools = listOf(
                Tool.Select to (TI.Hand to tr("تحديد", "Select")),
                Tool.Wall to (TI.Wall to tr("حائط", "Wall")),
                Tool.Door to (TI.Door to tr("باب", "Door")),
                Tool.Opening to (TI.Opening to tr("فتحة", "Opening")),
                Tool.Item to (TI.Pin to tr("عنصر", "Item")),
                Tool.Text to (TI.Text to tr("نص", "Text")),
            )
            for ((t, pair) in tools) {
                val on = t == tool
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (on) c.on else SolidColor(c.card))
                        .border(0.5.dp, c.line, RoundedCornerShape(12.dp))
                        .clickable { tool = t; sel = null; if (t != Tool.Wall) { chainLast = null; chainFirst = null } }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Ic(pair.first, if (on) c.onPri else c.ink, 21.dp)
                    Text(pair.second, color = if (on) c.onPri else c.ink, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
                }
            }
        }
    }

    noteEdit?.let { n -> NoteDialog(n, onDismiss = { noteEdit = null }) { nn ->
        commit(if (n.id == 0L) plan.copy(notes = plan.notes + nn.copy(id = newId())) else plan.copy(notes = plan.notes.map { if (it.id == n.id) nn else it }))
        noteEdit = null
    } }
    lengthEdit?.let { w ->
        var txt by remember(w.id) { mutableStateOf(String.format(Locale.US, "%.2f", w.length)) }
        AlertDialog(
            onDismissRequest = { lengthEdit = null },
            title = { Text(tr("طول الحائط", "Wall length")) },
            text = {
                Column {
                    Text(tr("اكتب الطول بالمتر. الطرف التاني للحائط هيتحرك، والحوائط المتصلة بيه معاه.", "Enter the length in metres. The wall's far end moves, and connected walls follow."), color = c.mut, fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    TField(txt, { txt = it }, "0.00", numeric = true)
                }
            },
            confirmButton = {
                TextButton({
                    val L = txt.replace(',', '.').replace('٫', '.').toFloatOrNull()
                    if (L != null && L > 0.05f && w.length > 1e-4f) {
                        val dir = (w.b - w.a) * (1f / w.length)
                        val nb = w.a + dir * L
                        commit(plan.moveVertex(w.b, V2(Math.round(nb.x * 100) / 100f, Math.round(nb.y * 100) / 100f)))
                    }
                    lengthEdit = null
                }) { Text(tr("تم", "Done"), color = c.pri) }
            },
            dismissButton = { TextButton({ lengthEdit = null }) { Text(tr("إلغاء", "Cancel"), color = c.mut) } },
            containerColor = c.card, titleContentColor = c.ink, textContentColor = c.mut,
        )
    }
    numberEdit?.let { it0 ->
        var txt by remember(it0.id) { mutableStateOf(it0.number.toString()) }
        val t = Repo.settings.type(it0.type)
        AlertDialog(
            onDismissRequest = { numberEdit = null },
            title = { Text(tr("رقم العنصر", "Item number")) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t.letter, color = c.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(10.dp))
                    TField(txt, { s -> txt = s.filter { ch -> ch.isDigit() } }, "1", numeric = true)
                }
            },
            confirmButton = {
                TextButton({
                    txt.toIntOrNull()?.takeIf { it > 0 }?.let { n -> commit(plan.copy(items = plan.items.map { x -> if (x.id == it0.id) x.copy(number = n) else x })) }
                    numberEdit = null
                }) { Text(tr("تم", "Done"), color = c.pri) }
            },
            dismissButton = { TextButton({ numberEdit = null }) { Text(tr("إلغاء", "Cancel"), color = c.mut) } },
            containerColor = c.card, titleContentColor = c.ink, textContentColor = c.mut,
        )
    }
    if (confirmLeave) AlertDialog(
        onDismissRequest = { confirmLeave = false },
        title = { Text(tr("تخرج من غير حفظ؟", "Leave without saving?")) },
        text = { Text(tr("التعديلات اللي عملتها هتضيع.", "Your changes will be lost.")) },
        confirmButton = { TextButton({ confirmLeave = false; nav.pop() }) { Text(tr("خروج", "Leave"), color = c.danger) } },
        dismissButton = { TextButton({ confirmLeave = false }) { Text(tr("كمّل", "Keep editing"), color = c.pri) } },
        containerColor = c.card, titleContentColor = c.ink, textContentColor = c.mut,
    )
}

@Composable
private fun ContextBar(title: String, actions: @Composable () -> Unit) {
    val c = LocalColors.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.card).border(0.5.dp, c.line, RoundedCornerShape(14.dp)).padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        actions()
    }
}

@Composable
private fun ContextAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, danger: Boolean = false, onClick: () -> Unit) {
    val c = LocalColors.current
    Column(
        Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Ic(icon, if (danger) c.danger else c.pri, 20.dp)
        Text(label, color = if (danger) c.danger else c.pri, fontSize = 11.sp, maxLines = 1)
    }
}

/** Text inside a section: wording, size (glass-lens slider), underline, and whether it names a place. */
@Composable
fun NoteDialog(n: Note, onDismiss: () -> Unit, onDone: (Note) -> Unit) {
    val c = LocalColors.current
    var text by remember { mutableStateOf(n.text) }
    var size by remember { mutableStateOf(n.size) }
    var under by remember { mutableStateOf(n.underline) }
    var place by remember { mutableStateOf(n.isPlace) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("نص", "Text")) },
        text = {
            Column {
                TField(text, { text = it }, tr("مثلًا: مطبخ، مخزن، قسم A", "e.g. Kitchen, Store, Section A"))
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(12.dp)).background(c.sec), contentAlignment = Alignment.Center) {
                    Text(
                        text.ifBlank { tr("معاينة", "Preview") }, color = c.ink, fontSize = size.sp, maxLines = 1,
                        fontWeight = if (place) FontWeight.Bold else FontWeight.Normal,
                        textDecoration = if (under) androidx.compose.ui.text.style.TextDecoration.Underline else null,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("الحجم", "Size"), color = c.ink, fontSize = 15.sp)
                    Spacer(Modifier.weight(1f))
                    Text("${size.toInt()}", color = c.mut, fontSize = 14.sp)
                }
                LensSlider(size, 10f..28f, { size = it }, step = 1f)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    Text(tr("خط تحت النص", "Underline"), color = c.ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    IosSwitch(under, { under = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("اسم مكان", "Place name"), color = c.ink, fontSize = 15.sp)
                        Text(tr("يتحسب في عدد الأماكن", "Counts toward places"), color = c.mut, fontSize = 12.sp)
                    }
                    IosSwitch(place, { place = it })
                }
            }
        },
        confirmButton = { TextButton({ if (text.isNotBlank()) onDone(n.copy(text = text.trim(), size = size, underline = under, isPlace = place)) else onDismiss() }) { Text(tr("تم", "Done"), color = c.pri) } },
        dismissButton = { TextButton(onDismiss) { Text(tr("إلغاء", "Cancel"), color = c.mut) } },
        containerColor = c.card, titleContentColor = c.ink, textContentColor = c.mut,
    )
}

