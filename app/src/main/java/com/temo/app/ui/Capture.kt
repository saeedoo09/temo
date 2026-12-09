package com.temo.app.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.opengl.GLSurfaceView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Session
import com.google.ar.core.TrackingFailureReason
import com.temo.app.ar.ArEngine
import com.temo.app.ar.ArSnapshot
import com.temo.app.data.Repo
import com.temo.app.model.Item
import com.temo.app.model.Plan
import com.temo.app.model.V2
import com.temo.app.model.Wall
import com.temo.app.model.bounds
import com.temo.app.model.isInside
import com.temo.app.model.nearestWall
import com.temo.app.model.newId
import com.temo.app.model.nextNumber
import com.temo.app.model.translate
import com.temo.app.render.PlanPainter
import com.temo.app.render.fmtM
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** What has been captured so far. Kept outside the screen so switching tabs doesn't lose it. */
object CaptureState {
    var plan by mutableStateOf(Plan())
    var chainFirst by mutableStateOf<V2?>(null)
    var chainLast by mutableStateOf<V2?>(null)
    /** Height (world y) of each item when it was placed, to draw it in the camera view. */
    val itemY = mutableMapOf<Long, Float>()
    val undo = mutableStateListOf<Triple<Plan, V2?, V2?>>()
    fun snapshot() { undo += Triple(plan, chainFirst, chainLast) }
    fun reset() { plan = Plan(); chainFirst = null; chainLast = null; itemY.clear(); undo.clear() }
}

private class PendingItem(val pos: V2, val y: Float, val camInside: Boolean, var photo: ByteArray? = null)

@Composable
fun CaptureScreen(nav: Nav) {
    val c = LocalColors.current
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val availability = remember { runCatching { ArCoreApk.getInstance().checkAvailability(ctx) }.getOrNull() }
    val unsupported = availability == ArCoreApk.Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE
    when {
        unsupported -> Fallback(nav, tr("الموبايل ده مش بيدعم ARCore. تقدر ترسم المكان بإيدك.", "This phone doesn't support ARCore. You can draw the site by hand."), null)
        !granted -> Fallback(nav, tr("TEMO محتاج الكاميرا عشان يلقط المكان. الصور مش بتخرج من الموبايل.", "TEMO needs the camera to capture the site. Nothing leaves your phone."), tr("السماح بالكاميرا", "Allow camera") to { ask.launch(Manifest.permission.CAMERA) })
        else -> ArCapture(nav)
    }
    LaunchedEffect(Unit) { if (!granted && !unsupported) ask.launch(Manifest.permission.CAMERA) }
    @Suppress("UNUSED_VARIABLE") val unused = c
}

@Composable
private fun Fallback(nav: Nav, msg: String, action: Pair<String, () -> Unit>?) {
    val c = LocalColors.current
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp).padding(bottom = 90.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Ic(TI.Capture, c.pri, 56.dp)
        Text(msg, color = c.ink, fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 18.dp))
        if (action != null) PrimaryButton(action.first, Modifier.fillMaxWidth(), icon = TI.Photo, onClick = action.second)
        Spacer(Modifier.height(10.dp))
        SoftButton(tr("رسم يدوي", "Draw by hand"), TI.Edit, Modifier.fillMaxWidth()) { nav.push(Screen.NewDrawing) }
    }
}

@Composable
private fun ArCapture(nav: Nav) {
    val c = LocalColors.current
    val ar = LocalAr.current
    val ctx = LocalContext.current
    val view = LocalView.current
    val activity = ctx as Activity
    val density = LocalDensity.current.density
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val engine = remember { ArEngine(activity) }
    var error by remember { mutableStateOf<String?>(null) }
    var installRequested by remember { mutableStateOf(false) }
    val glView = remember {
        GLSurfaceView(ctx).apply {
            preserveEGLContextOnPause = true
            setEGLContextClientVersion(2)
            setEGLConfigChooser(8, 8, 8, 8, 16, 0)
            setRenderer(engine)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
    }
    fun resume() {
        try {
            var s = engine.session
            if (s == null) {
                when (ArCoreApk.getInstance().requestInstall(activity, !installRequested)) {
                    ArCoreApk.InstallStatus.INSTALL_REQUESTED -> { installRequested = true; return }
                    else -> Unit
                }
                s = Session(ctx)
                engine.configure(s)
                engine.attach(s)
            }
            s.resume()
            glView.onResume()
            error = null
        } catch (e: Exception) {
            error = (if (ar) "تعذّر تشغيل الـ AR: " else "Couldn't start AR: ") + (e.message ?: e.javaClass.simpleName)
        }
    }
    fun pause() { glView.onPause(); engine.session?.pause() }
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, ev ->
            when (ev) {
                Lifecycle.Event.ON_RESUME -> resume()
                Lifecycle.Event.ON_PAUSE -> pause()
                else -> Unit
            }
        }
        lifecycle.addObserver(obs)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) resume()
        onDispose {
            lifecycle.removeObserver(obs)
            pause()
            val old = engine.session
            engine.session = null
            old?.close()
        }
    }

    // Per-frame state for the overlay.
    var snap by remember { mutableStateOf(ArSnapshot()) }
    var holdStart by remember { mutableStateOf(0L) }
    var anchor by remember { mutableStateOf<FloatArray?>(null) }
    var holdProgress by remember { mutableStateOf(0f) }
    var armed by remember { mutableStateOf(true) }
    var pending by remember { mutableStateOf<PendingItem?>(null) }
    var offset by remember { mutableStateOf(0f) }
    val st = Repo.settings
    LaunchedEffect(Unit) {
        while (true) {
            val now = withFrameNanos { it }
            val s = engine.latest
            snap = s
            val p = s.point
            if (!s.tracking || p == null || pending != null || !Repo.settings.autoRecognize) { holdProgress = 0f; anchor = null; continue }
            val a = anchor
            // Steadier hand needed as sensitivity goes up: 2 cm at 100 %, 8 cm at 20 %.
            val thr = 0.02f + (100f - Repo.settings.sensitivity) / 80f * 0.06f
            val moved = a == null || hypot(hypot(p[0] - a[0], p[1] - a[1]), p[2] - a[2]) > thr
            if (moved) {
                if (a != null && hypot(hypot(p[0] - a[0], p[1] - a[1]), p[2] - a[2]) > 0.15f) armed = true
                anchor = p; holdStart = now; holdProgress = 0f
            } else if (armed) {
                holdProgress = ((now - holdStart) / 1e9f / Repo.settings.holdSeconds).coerceIn(0f, 1f)
                if (holdProgress >= 1f) {
                    armed = false
                    holdProgress = 0f
                    haptic(view)
                    val camInside = CaptureState.plan.isInside(V2(s.camX, s.camZ))
                    val pi = PendingItem(V2(p[0], p[2]), p[1], camInside)
                    if (Repo.settings.itemPhotos) engine.photoRequest = { bytes -> pi.photo = bytes }
                    pending = pi
                }
            }
        }
    }

    fun floorPoint(): V2? = snap.point?.let { V2(it[0], it[2]) }

    fun addCorner() {
        val raw = floorPoint() ?: return
        val last = CaptureState.chainLast
        var q = raw
        if (last != null && Repo.settings.snap90) {
            // Straighten relative to the first wall, so rooms that aren't aligned to north still square up.
            val baseW = CaptureState.plan.walls.firstOrNull()
            val base = baseW?.let { atan2(it.b.y - it.a.y, it.b.x - it.a.x) } ?: 0f
            val ang = atan2(raw.y - last.y, raw.x - last.x)
            val rel = ang - base
            val quarter = (Math.PI / 2).toFloat()
            val k = (rel / quarter).roundToInt()
            if (baseW != null && kotlin.math.abs(rel - k * quarter) < 0.21f) {
                val len = raw.dist(last)
                val a = base + k * quarter
                q = V2(last.x + cos(a) * len, last.y + sin(a) * len)
            }
        }
        val first = CaptureState.chainFirst
        CaptureState.snapshot()
        if (last == null) { CaptureState.chainFirst = q; CaptureState.chainLast = q }
        else {
            CaptureState.plan = CaptureState.plan.copy(walls = CaptureState.plan.walls + Wall(newId(), last, q))
            CaptureState.chainLast = q
            if (first != null && q.dist(first) < 0.01f) { CaptureState.chainFirst = null; CaptureState.chainLast = null }
        }
        haptic(view)
    }

    fun closeShape() {
        val first = CaptureState.chainFirst ?: return
        val last = CaptureState.chainLast ?: return
        if (first.dist(last) < 0.05f || CaptureState.plan.walls.isEmpty()) return
        CaptureState.snapshot()
        CaptureState.plan = CaptureState.plan.copy(walls = CaptureState.plan.walls + Wall(newId(), last, first))
        CaptureState.chainFirst = null; CaptureState.chainLast = null
        haptic(view)
    }

    fun addItem(type: String, side: String, pos: V2, y: Float, photo: ByteArray?) {
        CaptureState.snapshot()
        val plan = CaptureState.plan
        val onWall = if (side == Item.CEILING) pos else plan.nearestWall(pos)?.takeIf { it.dist < 0.6f }?.point ?: pos
        val id = newId()
        val photoPath = photo?.let { saveTrainingPhoto(it, type) }
        CaptureState.plan = plan.copy(items = plan.items + Item(id, type, plan.nextNumber(type), onWall, side, photoPath))
        CaptureState.itemY[id] = y
        haptic(view)
    }

    fun finish() {
        val p = CaptureState.plan
        if (p.walls.isEmpty() && p.items.isEmpty()) {
            Toast.makeText(ctx, if (ar) "لسه مفيش حاجة اتلقطت" else "Nothing captured yet", Toast.LENGTH_SHORT).show(); return
        }
        val b = p.bounds()
        val norm = p.translate(-b.minX, -b.minY).let { pl ->
            pl.copy(
                walls = pl.walls.map { it.copy(a = r2(it.a), b = r2(it.b)) },
                items = pl.items.map { it.copy(pos = r2(it.pos)) },
            )
        }
        CaptureState.reset()
        nav.push(Screen.SaveNew(norm))
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView({ glView }, Modifier.fillMaxSize())
        // Overlay: captured walls on the floor, the live segment, items, and the reticle.
        val pulse = rememberInfiniteTransition(label = "pulse")
        val pt by pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "p")
        val painter = remember(density) { PlanPainter(density) }
        val green = if (c.dark) listOf(Color(0xFF7CC096), Color(0xFF8FA65A)) else listOf(Color(0xFF72B08D), Color(0xFF2E7D5B))
        Canvas(
            Modifier.fillMaxSize().pointerInput(Unit) {
                // Drag left = farther, drag right = closer.
                detectHorizontalDragGestures { _, dx ->
                    offset = (offset - dx / (250f * density)).coerceIn(-5f, 10f)
                    engine.distOffset = offset
                }
            },
        ) {
            val s = snap
            if (s.tracking) {
                val fy = s.floorY
                val wallCol = Color.White
                for (w in CaptureState.plan.walls) {
                    val a = ArEngine.project(s, w.a.x, fy, w.a.y)
                    val b = ArEngine.project(s, w.b.x, fy, w.b.y)
                    if (a != null && b != null) {
                        drawLine(Color.Black.copy(alpha = 0.35f), Offset(a.first, a.second), Offset(b.first, b.second), 7f * density)
                        drawLine(wallCol, Offset(a.first, a.second), Offset(b.first, b.second), 3.5f * density)
                        val mid = Offset((a.first + b.first) / 2, (a.second + b.second) / 2)
                        drawIntoCanvas { cv -> label(cv.nativeCanvas, fmtM(w.length, ar), mid.x, mid.y, density) }
                    }
                }
                val last = CaptureState.chainLast
                val fp = floorPoint()
                if (last != null && fp != null) {
                    val a = ArEngine.project(s, last.x, fy, last.y)
                    val b = ArEngine.project(s, fp.x, fy, fp.y)
                    if (a != null && b != null) {
                        drawLine(green[0], Offset(a.first, a.second), Offset(b.first, b.second), 3f * density, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f * density, 7f * density)))
                        drawIntoCanvas { cv -> label(cv.nativeCanvas, fmtM(last.dist(fp), ar), (a.first + b.first) / 2, (a.second + b.second) / 2, density) }
                    }
                    a?.let { drawCircle(Color.White, 5f * density, Offset(it.first, it.second)) }
                }
                for (it in CaptureState.plan.items) {
                    val y = CaptureState.itemY[it.id] ?: (fy + 1.2f)
                    val sp = ArEngine.project(s, it.pos.x, y, it.pos.y) ?: continue
                    val t = Repo.settings.type(it.type)
                    drawIntoCanvas { cv ->
                        painter.drawShape(cv.nativeCanvas, t, sp.first, sp.second, 22f * density, green[0].toArgb(), Color.Black.copy(alpha = 0.5f).toArgb())
                        label(cv.nativeCanvas, "${t.letter}${it.number}", sp.first, sp.second - 20f * density, density)
                    }
                }
            }
            // Reticle with a green→olive pulse.
            val center = Offset(size.width / 2, size.height / 2)
            val r = 26f * density
            val brush = Brush.linearGradient(green, Offset(center.x - r, center.y - r), Offset(center.x + r, center.y + r))
            drawCircle(brush, r * (1f + pt * 0.9f), center, alpha = (1f - pt) * 0.55f, style = Stroke(2.5f * density))
            drawCircle(Color.Black.copy(alpha = 0.25f), r, center, style = Stroke(5f * density))
            drawCircle(if (s.tracking) brush else SolidColor(Color.White.copy(alpha = 0.6f)), r, center, style = Stroke(2.5f * density))
            drawCircle(Color.White, 3f * density, center)
            for (i in 0 until 4) {
                val a = i * Math.PI.toFloat() / 2
                val o = Offset(cos(a), sin(a))
                drawLine(Color.White, center + o * (r + 5f * density), center + o * (r + 12f * density), 2f * density)
            }
            if (holdProgress > 0.02f) {
                drawArc(brush, -90f, 360f * holdProgress, false, Offset(center.x - r - 9f * density, center.y - r - 9f * density), Size((r + 9f * density) * 2, (r + 9f * density) * 2), style = Stroke(4f * density))
            }
        }
        // Distance under the reticle.
        Column(Modifier.align(Alignment.Center).padding(top = 120.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (snap.tracking) GlassPill(fmtM(snap.distance, ar) + if (offset != 0f) (if (ar) "  · يدوي" else "  · manual") else "")
            if (offset != 0f) {
                Spacer(Modifier.height(6.dp))
                Text(tr("رجوع للتلقائي", "Back to auto"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.45f)).clickable { offset = 0f; engine.distOffset = 0f }.padding(horizontal = 10.dp, vertical = 5.dp))
            }
        }
        // Top: status and a live top-down preview.
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                val msg = when {
                    error != null -> error!!
                    !snap.tracking -> when (snap.failure) {
                        TrackingFailureReason.INSUFFICIENT_LIGHT -> tr("الإضاءة ضعيفة", "Too dark")
                        TrackingFailureReason.EXCESSIVE_MOTION -> tr("حرّك الموبايل أبطأ", "Move more slowly")
                        TrackingFailureReason.INSUFFICIENT_FEATURES -> tr("وجّه الكاميرا على مكان فيه تفاصيل", "Point at something with more detail")
                        else -> tr("حرّك الموبايل ببطء يمين وشمال", "Move the phone slowly side to side")
                    }
                    !snap.hasFloor -> tr("وجّه الكاميرا للأرض لحد ما تتعرف عليها", "Point at the floor until it's found")
                    CaptureState.chainLast == null -> tr("صوّب على ركن وادوس +", "Aim at a corner and tap +")
                    else -> tr("صوّب على الركن اللي بعده. اسحب شمال/يمين لضبط المسافة.", "Aim at the next corner. Drag left/right to adjust distance.")
                }
                GlassPill(msg)
            }
            Spacer(Modifier.width(10.dp))
            if (CaptureState.plan.walls.isNotEmpty() || CaptureState.plan.items.isNotEmpty()) {
                Box(Modifier.size(96.dp).clip(RoundedCornerShape(14.dp)).background(c.card.copy(alpha = 0.88f)).border(0.5.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(14.dp))) {
                    PlanView(CaptureState.plan, Modifier.fillMaxSize(), compact = true)
                }
            }
        }
        // Bottom controls, above the tab bar.
        Row(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 88.dp, start = 16.dp, end = 16.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
        ) {
            CamBtn(TI.Undo, tr("تراجع", "Undo"), enabled = CaptureState.undo.isNotEmpty()) {
                val (p, f, l) = CaptureState.undo.removeAt(CaptureState.undo.lastIndex)
                CaptureState.plan = p; CaptureState.chainFirst = f; CaptureState.chainLast = l
            }
            CamBtn(null, "G", glyph = Repo.settings.type("G")) {
                val p = snap.point ?: return@CamBtn
                addItem("G", Item.CEILING, V2(p[0], p[2]), p[1], null)
            }
            // Big shutter: add a corner.
            Box(
                Modifier.size(76.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f)).border(3.dp, Color.White, CircleShape)
                    .clickable(enabled = snap.tracking) { addCorner() }.padding(7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.fillMaxSize().clip(CircleShape).background(Brush.linearGradient(green)), contentAlignment = Alignment.Center) { Ic(TI.Plus, Color.White, 30.dp) }
            }
            CamBtn(TI.Corner, tr("قفل", "Close"), enabled = CaptureState.chainFirst != null && CaptureState.plan.walls.isNotEmpty()) { closeShape() }
            CamBtn(TI.Check, tr("حفظ", "Done"), highlight = true) { finish() }
        }
        Text(
            tr("رسم يدوي", "Draw by hand"), color = Color.White, fontSize = 12.sp,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 172.dp)
                .clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.4f)).clickable { nav.push(Screen.NewDrawing) }.padding(horizontal = 12.dp, vertical = 5.dp),
        )
        pending?.let { pi ->
            TypePicker(
                camInside = pi.camInside,
                onPick = { type, side -> addItem(type, side, pi.pos, pi.y, pi.photo); pending = null },
                onCancel = { pending = null },
            )
        }
    }
}

private fun r2(v: V2) = V2((v.x * 100).roundToInt() / 100f, (v.y * 100).roundToInt() / 100f)

/** Saves a captured item photo under images/train/<type>/ so it can train recognition later. */
private fun saveTrainingPhoto(jpeg: ByteArray, type: String): String? = runCatching {
    val src = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: return null
    val m = android.graphics.Matrix().apply { postRotate(90f) }
    val rot = android.graphics.Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    val side = (minOf(rot.width, rot.height) * 0.7f).toInt()
    val crop = android.graphics.Bitmap.createBitmap(rot, (rot.width - side) / 2, (rot.height - side) / 2, side, side)
    val dir = java.io.File(Repo.imageDir, "train/$type").apply { mkdirs() }
    val f = java.io.File(dir, "${type}_${System.currentTimeMillis()}.jpg")
    f.outputStream().use { crop.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
    f.absolutePath
}.getOrNull()

private fun label(cv: android.graphics.Canvas, s: String, x: Float, y: Float, density: Float) {
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 12f * density; color = android.graphics.Color.WHITE; textAlign = android.graphics.Paint.Align.CENTER
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    val w = p.measureText(s)
    val bg = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0x99000000.toInt() }
    cv.drawRoundRect(x - w / 2 - 6 * density, y - 14 * density, x + w / 2 + 6 * density, y + 5 * density, 8 * density, 8 * density, bg)
    cv.drawText(s, x, y, p)
}

@Composable
private fun GlassPill(text: String) {
    Text(
        text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha = 0.45f)).border(0.5.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

@Composable
private fun CamBtn(icon: androidx.compose.ui.graphics.vector.ImageVector?, label: String, enabled: Boolean = true, highlight: Boolean = false, glyph: com.temo.app.model.ItemType? = null, onClick: () -> Unit) {
    val c = LocalColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(50.dp).clip(CircleShape)
                .background(if (highlight) c.on else SolidColor(Color.Black.copy(alpha = 0.45f)))
                .border(0.5.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            if (glyph != null) ShapeGlyph(glyph, 20.dp, Color.White)
            else if (icon != null) Ic(icon, if (highlight) c.onPri else Color.White.copy(alpha = if (enabled) 1f else 0.4f), 22.dp)
        }
        Text(label, color = Color.White, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Appears after holding steady on a wall item: choose L / F / B, inside or outside. */
@Composable
private fun TypePicker(camInside: Boolean, onPick: (String, String) -> Unit, onCancel: () -> Unit) {
    val c = LocalColors.current
    val ar = LocalAr.current
    var side by remember { mutableStateOf(if (camInside) Item.IN else Item.OUT) }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).clickable(onClick = onCancel), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp).clip(RoundedCornerShape(24.dp)).background(c.card).clickable(enabled = false) {}.padding(18.dp),
        ) {
            Text(tr("إيه العنصر ده؟", "What is this item?"), color = c.ink, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text(tr("هيترقّم تلقائي ويتحط على أقرب حائط", "It's numbered automatically and placed on the nearest wall"), color = c.mut, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
            Segmented(listOf(sideName(Item.IN, ar), sideName(Item.OUT, ar)), if (side == Item.IN) 0 else 1, Modifier.fillMaxWidth()) { side = if (it == 0) Item.IN else Item.OUT }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (k in listOf("L", "F", "B")) {
                    val t = Repo.settings.type(k)
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(c.sec).border(0.5.dp, c.line, RoundedCornerShape(16.dp))
                            .clickable { onPick(k, side) }.padding(vertical = 14.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        ShapeGlyph(t, 30.dp)
                        Text("${t.letter}${CaptureState.plan.nextNumber(k)}", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                        Text(typeName(k, ar), color = c.mut, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(tr("إلغاء", "Cancel"), color = c.pri, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onCancel).padding(10.dp))
        }
    }
}
