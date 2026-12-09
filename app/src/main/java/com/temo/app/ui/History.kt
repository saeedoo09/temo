package com.temo.app.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.temo.app.data.Repo
import com.temo.app.model.Item
import com.temo.app.model.Project
import com.temo.app.model.TypeKeys
import com.temo.app.model.count
import com.temo.app.model.mergePlans
import com.temo.app.model.places
import com.temo.app.model.totalWallLength
import com.temo.app.render.fmtM
import java.text.DateFormat
import java.util.Date

fun fmtDate(t: Long): String = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(t))

@Composable
fun HistoryScreen(nav: Nav) {
    val c = LocalColors.current
    var q by remember { mutableStateOf("") }
    val list = Repo.projects.filter {
        q.isBlank() || it.name.contains(q, true) || it.site.contains(q, true) || it.company.contains(q, true)
    }
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("السجل", "History"), color = c.ink, fontSize = 32.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                CircleBtn(TI.Plus, tint = c.pri) { nav.push(Screen.NewDrawing) }
            }
        }
        item { TField(q, { q = it }, tr("ابحث باسم الموقع أو الشركة", "Search by site or company"), leading = TI.Search) }
        if (list.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(top = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Ic(TI.Layers, c.mut, 44.dp)
                Text(
                    if (q.isBlank()) tr("لسه مفيش معاينات. ابدأ من تبويب الالتقاط.", "No surveys yet. Start from the Capture tab.") else tr("مفيش نتائج", "No results"),
                    color = c.mut, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
        items(list, key = { it.id }) { p -> ProjectCard(p) { nav.push(Screen.Detail(p.id)) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProjectCard(p: Project, onClick: () -> Unit) {
    val c = LocalColors.current
    val ar = LocalAr.current
    TCard(Modifier.clickable(onClick = onClick)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(84.dp).clip(RoundedCornerShape(12.dp)).background(c.sec)) {
                PlanView(p.plan, Modifier.fillMaxSize(), compact = true)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, color = c.ink, fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = listOf(p.site, fmtDate(p.updatedAt)).filter { it.isNotBlank() }.joinToString(" · ")
                Text(sub, color = c.mut, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (k in TypeKeys) {
                        val n = p.plan.count(k)
                        if (n == 0) continue
                        val t = Repo.settings.type(k)
                        Chip("${t.letter} $n", leading = { ShapeGlyph(t, 12.dp) })
                    }
                    Chip(fmtM(p.plan.totalWallLength(), ar))
                }
            }
            Ic(TI.Chevron, c.mut, 18.dp, Modifier.mirrorIfRtl(TI.Chevron))
        }
    }
}

@Composable
fun DetailScreen(nav: Nav, id: String) {
    val c = LocalColors.current
    val ar = LocalAr.current
    val p = Repo.get(id) ?: run { nav.pop(); return }
    var confirmDelete by remember { mutableStateOf(false) }
    var mergePick by remember { mutableStateOf(false) }
    var mergeWith by remember { mutableStateOf<Project?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Header(p.name, onBack = { nav.pop() }) {
            CircleBtn(TI.Edit, tint = c.pri) { nav.push(Screen.Editor(p.id)) }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 40.dp)) {
            if (p.siteLogo != null || p.companyLogo != null) {
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    LogoThumb(p.companyLogo, p.company)
                    Spacer(Modifier.weight(1f))
                    LogoThumb(p.siteLogo, p.site)
                }
            }
            TCard {
                PlanView(p.plan, Modifier.fillMaxWidth().aspectRatio(1.15f), zoomable = true)
                Text(
                    tr("قرّب بصباعين، ودوس مرتين يرجع", "Pinch to zoom, double-tap to reset"),
                    color = c.mut, fontSize = 11.5.sp, modifier = Modifier.padding(start = 14.dp, bottom = 10.dp, end = 14.dp),
                )
            }
            val info = listOf(
                tr("الموقع", "Site") to p.site,
                tr("الشركة", "Company") to p.company,
                tr("الفني", "Technician") to p.technician,
                tr("التاريخ", "Date") to fmtDate(p.createdAt),
            ).filter { it.second.isNotBlank() }
            SectionTitle(tr("الملخص", "Summary"))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat(tr("الأماكن", "Places"), p.plan.places().toString(), Modifier.weight(1f))
                Stat(tr("الحوائط", "Walls"), p.plan.walls.size.toString(), Modifier.weight(1f))
                Stat(tr("إجمالي الأطوال", "Total length"), fmtM(p.plan.totalWallLength(), ar), Modifier.weight(1.4f))
            }
            SectionTitle(tr("العناصر", "Items"))
            CountsTable(p, emptySet())
            if (info.isNotEmpty()) {
                SectionTitle(tr("البيانات", "Details"))
                TCard {
                    info.forEachIndexed { i, (k, v) ->
                        if (i > 0) RowDivider()
                        SetRow(k) { Text(v, color = c.mut, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
            SectionTitle(tr("الإجراءات", "Actions"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton("PDF", TI.Doc, Modifier.weight(1f)) { nav.push(Screen.Export(p.id)) }
                SoftButton(tr("صورة", "Image"), TI.Image, Modifier.weight(1f)) { nav.push(Screen.Export(p.id)) }
                SoftButton(tr("دمج", "Merge"), TI.Merge, Modifier.weight(1f)) { mergePick = true }
                SoftButton(tr("حذف", "Delete"), TI.Trash, Modifier.weight(1f), danger = true) { confirmDelete = true }
            }
            if (p.original != p.plan) {
                Spacer(Modifier.height(10.dp))
                TCard { SetRow(tr("الرجوع للمسح الأصلي", "Restore original scan"), tr("التعديلات هتتلغي، والأصل محفوظ دايمًا", "Edits are discarded; the original is always kept"), onClick = { confirmRestore = true }) { Ic(TI.Restore, c.pri) } }
            }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(tr("حذف المعاينة؟", "Delete survey?")) },
        text = { Text(tr("\"${p.name}\" هتتمسح نهائيًا من الموبايل.", "\"${p.name}\" will be removed from this phone for good.")) },
        confirmButton = { TextButton({ Repo.delete(p); confirmDelete = false; nav.pop() }) { Text(tr("حذف", "Delete"), color = c.danger) } },
        dismissButton = { TextButton({ confirmDelete = false }) { Text(tr("إلغاء", "Cancel"), color = c.pri) } },
        containerColor = c.card, titleContentColor = c.ink, textContentColor = c.mut,
    )
    if (confirmRestore) AlertDialog(
        onDismissRequest = { confirmRestore = false },
        title = { Text(tr("الرجوع للأصل؟", "Restore original?")) },
        text = { Text(tr("هيرجع المخطط زي ما اتلقط بالظبط.", "The plan goes back to exactly how it was captured.")) },
        confirmButton = { TextButton({ Repo.save(p.copy(plan = p.original, updatedAt = System.currentTimeMillis())); confirmRestore = false }) { Text(tr("رجوع", "Restore"), color = c.pri) } },
        dismissButton = { TextButton({ confirmRestore = false }) { Text(tr("إلغاء", "Cancel"), color = c.mut) } },
        containerColor = c.card, titleContentColor = c.ink, textContentColor = c.mut,
    )
    if (mergePick) {
        val others = Repo.projects.filter { it.id != p.id }
        AlertDialog(
            onDismissRequest = { mergePick = false },
            title = { Text(tr("دمج مع", "Merge with")) },
            text = {
                if (others.isEmpty()) Text(tr("مفيش معاينات تانية.", "There are no other surveys."))
                else Column(Modifier.verticalScroll(rememberScrollState())) {
                    others.forEach { o ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { mergeWith = o; mergePick = false }.padding(vertical = 10.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(c.sec)) { PlanView(o.plan, Modifier.fillMaxSize(), compact = true) }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(o.name, color = c.ink, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(fmtDate(o.updatedAt), color = c.mut, fontSize = 12.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton({ mergePick = false }) { Text(tr("إلغاء", "Cancel"), color = c.pri) } },
            containerColor = c.card, titleContentColor = c.ink, textContentColor = c.mut,
        )
    }
    mergeWith?.let { o ->
        AlertDialog(
            onDismissRequest = { mergeWith = null },
            title = { Text(tr("تأكيد الدمج", "Confirm merge")) },
            text = { Text(tr("هتتعمل معاينة جديدة فيها \"${p.name}\" و\"${o.name}\" جنب بعض، وترقيم التانية يكمل بعد الأولى. الأصلين هيفضلوا زي ما هما.", "A new survey will hold \"${p.name}\" and \"${o.name}\" side by side; the second one's numbers continue after the first. Both originals stay as they are.")) },
            confirmButton = {
                TextButton({
                    val now = System.currentTimeMillis()
                    val merged = mergePlans(p.plan, o.plan)
                    val np = p.copy(id = Repo.newProjectId(), name = "${p.name} + ${o.name}", createdAt = now, updatedAt = now, plan = merged, original = merged)
                    Repo.save(np)
                    mergeWith = null
                    nav.replace(Screen.Detail(np.id))
                }) { Text(tr("دمج", "Merge"), color = c.pri) }
            },
            dismissButton = { TextButton({ mergeWith = null }) { Text(tr("إلغاء", "Cancel"), color = c.mut) } },
            containerColor = c.card, titleContentColor = c.ink, textContentColor = c.mut,
        )
    }
}

@Composable
fun LogoThumb(path: String?, name: String) {
    val c = LocalColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        val bmp = remember(path) { path?.let { runCatching { BitmapFactory.decodeFile(it) }.getOrNull() } }
        if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.height(34.dp).width(60.dp), contentScale = ContentScale.Fit)
        if (name.isNotBlank()) Text(name, color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.padding(horizontal = 6.dp))
    }
}

@Composable
fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    val c = LocalColors.current
    TCard(modifier, pad = 12.dp) {
        Text(value, color = c.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, color = c.mut, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Per type: inside, outside, ceiling and total. Types in [hidden] are left out. */
@Composable
fun CountsTable(p: Project, hidden: Set<String>) {
    val c = LocalColors.current
    val ar = LocalAr.current
    TCard {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(tr("النوع", "Type"), color = c.mut, fontSize = 12.sp, modifier = Modifier.weight(2.2f))
            for (h in listOf(tr("داخلي", "In"), tr("خارجي", "Out"), tr("سقف", "Ceil."), tr("الإجمالي", "Total")))
                Text(h, color = c.mut, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f))
        }
        val keys = TypeKeys.filter { it !in hidden }
        keys.forEach { k ->
            RowDivider()
            val t = Repo.settings.type(k)
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(2.2f), verticalAlignment = Alignment.CenterVertically) {
                    ShapeGlyph(t, 16.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("${t.letter} · ${typeName(k, ar)}", color = c.ink, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                for (s in listOf(Item.IN, Item.OUT, Item.CEILING)) {
                    val n = p.plan.count(k, s)
                    Text(if (n == 0) "–" else "$n", color = if (n == 0) c.mut else c.ink, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                }
                Text("${p.plan.count(k)}", color = c.pri, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
    }
}
