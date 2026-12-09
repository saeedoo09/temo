package com.temo.app.ui

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.temo.app.data.Repo
import com.temo.app.model.TypeKeys
import com.temo.app.model.count
import com.temo.app.render.Exporter
import com.temo.app.render.ReportRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Choose PDF or image, tick which item types appear, preview, then share or save. */
@Composable
fun ExportScreen(nav: Nav, id: String) {
    val c = LocalColors.current
    val ar = LocalAr.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val p = Repo.get(id) ?: run { nav.pop(); return }
    val types = Repo.settings.types
    var pdf by remember { mutableStateOf(true) }
    // Everything starts ticked; a type that is not on the plan is unticked and can't be ticked.
    var checked by remember { mutableStateOf(TypeKeys.filter { p.plan.count(it) > 0 }.toSet()) }
    val hidden = TypeKeys.toSet() - checked
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(hidden, types) {
        preview = withContext(Dispatchers.Default) { ReportRenderer(p, types, hidden, ar).bitmap(1.6f) }
    }
    fun run(save: Boolean) {
        if (busy) return
        busy = true
        scope.launch {
            val f = withContext(Dispatchers.IO) { Exporter.make(ctx, p, types, hidden, ar, pdf) }
            busy = false
            if (save) {
                val ok = withContext(Dispatchers.IO) { Exporter.saveToDevice(ctx, f) }
                Toast.makeText(ctx, if (ok) (if (pdf) (if (ar) "اتحفظ في Download/TEMO" else "Saved to Download/TEMO") else (if (ar) "اتحفظت في Pictures/TEMO" else "Saved to Pictures/TEMO")) else (if (ar) "استخدم المشاركة للحفظ" else "Use Share to save"), Toast.LENGTH_SHORT).show()
            } else Exporter.share(ctx, f)
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Header(tr("تصدير", "Export"), onBack = { nav.pop() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Segmented(listOf("PDF", tr("صورة عالية الجودة", "High-res image")), if (pdf) 0 else 1, Modifier.fillMaxWidth()) { pdf = it == 0 }
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier.fillMaxWidth(0.72f).align(Alignment.CenterHorizontally).aspectRatio(595f / 842f)
                    .clip(RoundedCornerShape(10.dp)).background(androidx.compose.ui.graphics.Color.White).border(0.5.dp, c.line, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                val b = preview
                if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize())
                else CircularProgressIndicator(color = c.pri, strokeWidth = 2.dp)
            }
            SectionTitle(tr("العناصر اللي تظهر في التقرير", "Items shown in the report"))
            TCard {
                TypeKeys.forEachIndexed { i, k ->
                    if (i > 0) RowDivider()
                    val t = types.first { it.key == k }
                    val n = p.plan.count(k)
                    val present = n > 0
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(k in checked, enabled = present) { on -> checked = if (on) checked + k else checked - k }
                        Spacer(Modifier.width(12.dp))
                        ShapeGlyph(t, 18.dp, if (present) c.pri else c.mut)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${t.letter} · ${typeName(k, ar)}", color = if (present) c.ink else c.mut, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (!present) Text(tr("مش موجود في الخريطة", "Not on the plan"), color = c.mut, fontSize = 12.sp)
                        }
                        Text("$n", color = if (present) c.ink else c.mut, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Text(
                tr("اللي ملوش ✓ مش هيظهر في الرسمة ولا المفتاح ولا الجداول.", "Unticked types are left out of the drawing, the legend and the tables."),
                color = c.mut, fontSize = 12.sp, modifier = Modifier.padding(6.dp),
            )
            Spacer(Modifier.height(16.dp))
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SoftButton(tr("حفظ في الموبايل", "Save to phone"), TI.Doc, Modifier.weight(1f)) { run(save = true) }
            PrimaryButton(if (busy) "…" else tr("مشاركة", "Share"), Modifier.weight(1.4f), icon = TI.Share, enabled = !busy) { run(save = false) }
        }
    }
}
