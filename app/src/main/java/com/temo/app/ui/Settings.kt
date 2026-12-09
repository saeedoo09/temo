package com.temo.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.temo.app.R
import com.temo.app.data.Repo
import com.temo.app.model.ItemType
import com.temo.app.model.Shapes
import com.temo.app.model.TypeKeys
import com.temo.app.render.Logos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun SettingsScreen() {
    val c = LocalColors.current
    val ar = LocalAr.current
    val s = Repo.settings
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var editType by remember { mutableStateOf<ItemType?>(null) }
    var editText by remember { mutableStateOf<Pair<String, String>?>(null) }
    val pickLogo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val path = withContext(Dispatchers.Default) { Logos.import(ctx, uri, Repo.settings.removeLogoBg) }
            if (path != null) Repo.updateSettings { it.copy(companyLogo = path) }
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 120.dp)) {
        Text(tr("الضبط", "Settings"), color = c.ink, fontSize = 32.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))

        SectionTitle(tr("الالتقاط", "Capture"))
        TCard {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("مدة التثبيت على العنصر", "Hold time on an item"), color = c.ink, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Text(String.format(Locale.US, "%.1f", s.holdSeconds) + tr(" ث", " s"), color = c.pri, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                LensSlider(s.holdSeconds, 1f..4f, { v -> Repo.updateSettings { it.copy(holdSeconds = v) } }, step = 0.5f)
            }
            RowDivider()
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("حساسية الثبات", "Steadiness sensitivity"), color = c.ink, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Text("${s.sensitivity.toInt()}%", color = c.pri, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                LensSlider(s.sensitivity, 20f..100f, { v -> Repo.updateSettings { it.copy(sensitivity = v) } }, step = 5f)
                Text(tr("كل ما تعلى، لازم إيدك تثبت أكتر عشان العنصر يتسجل.", "Higher means your hand must be steadier before an item registers."), color = c.mut, fontSize = 12.sp)
            }
            RowDivider()
            SetRow(tr("اطلب النوع عند التثبيت", "Ask for type when holding"), tr("يظهر اختيار L / F / B بعد مدة التثبيت", "Shows the L / F / B choice after the hold time")) { IosSwitch(s.autoRecognize, { v -> Repo.updateSettings { it.copy(autoRecognize = v) } }) }
            RowDivider()
            SetRow(tr("حفظ صورة لكل عنصر", "Save a photo of each item"), tr("للمرجع ولتدريب التعرف التلقائي بعدين", "For reference, and to train automatic recognition later")) { IosSwitch(s.itemPhotos, { v -> Repo.updateSettings { it.copy(itemPhotos = v) } }) }
            RowDivider()
            SetRow(tr("الاهتزاز", "Haptics")) { IosSwitch(s.haptics, { v -> Repo.updateSettings { it.copy(haptics = v) } }) }
        }

        SectionTitle(tr("المخطط", "Plan"))
        TCard {
            SetRow(tr("زوايا 90° تلقائي", "Snap to 90°"), tr("الحوائط تتظبط أفقي ورأسي", "Walls straighten to horizontal and vertical")) { IosSwitch(s.snap90, { v -> Repo.updateSettings { it.copy(snap90 = v) } }) }
            RowDivider()
            SetRow(tr("إظهار أطوال الحوائط", "Show wall lengths")) { IosSwitch(s.showLengths, { v -> Repo.updateSettings { it.copy(showLengths = v) } }) }
        }

        SectionTitle(tr("العناصر والترقيم", "Items & numbering"))
        TCard {
            TypeKeys.forEachIndexed { i, k ->
                if (i > 0) RowDivider()
                val t = s.type(k)
                SetRow(typeName(k, ar), tr("الترقيم: ${t.letter}1، ${t.letter}2، ${t.letter}3…", "Numbering: ${t.letter}1, ${t.letter}2, ${t.letter}3…"), onClick = { editType = t }) {
                    ShapeGlyph(t, 22.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(t.letter, color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(6.dp))
                    Ic(TI.Chevron, c.mut, 16.dp, Modifier.mirrorIfRtl(TI.Chevron))
                }
            }
        }
        Text(tr("كل نوع ليه عداد لوحده. المس النوع عشان تغير الحرف أو الشكل.", "Each type has its own counter. Tap a type to change its letter or shape."), color = c.mut, fontSize = 12.sp, modifier = Modifier.padding(6.dp))

        SectionTitle(tr("التقرير", "Report"))
        TCard {
            SetRow(tr("اسم الشركة", "Company name"), onClick = { editText = "company" to s.companyName }) {
                Text(s.companyName.ifBlank { tr("غير محدد", "Not set") }, color = c.mut, fontSize = 15.sp, maxLines = 1)
            }
            RowDivider()
            SetRow(tr("لوجو الشركة", "Company logo"), tr("يظهر فوق على الشمال", "Shown at the top left"), onClick = { pickLogo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                LogoThumb(s.companyLogo, "")
                if (s.companyLogo == null) Text(tr("اختيار", "Choose"), color = c.pri, fontSize = 15.sp)
            }
            RowDivider()
            SetRow(tr("اسم الفني", "Technician"), onClick = { editText = "tech" to s.technician }) {
                Text(s.technician.ifBlank { tr("غير محدد", "Not set") }, color = c.mut, fontSize = 15.sp, maxLines = 1)
            }
            RowDivider()
            SetRow(tr("قص خلفية اللوجو", "Remove logo background"), tr("يفضل اللوجو بس", "Keeps only the logo")) { IosSwitch(s.removeLogoBg, { v -> Repo.updateSettings { it.copy(removeLogoBg = v) } }) }
        }

        SectionTitle(tr("عن التطبيق", "About"))
        TCard(pad = 20.dp) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(84.dp).clip(RoundedCornerShape(20.dp)).background(androidx.compose.ui.graphics.Color(0xFF2E7D5B))) {
                    Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.fillMaxSize())
                }
                Text("TEMO", color = c.ink, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                Text("Make it easy for you", color = c.pri, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text(
                    tr(
                        "TEMO بيساعدك ترسم المكان من فوق بالكاميرا وتعدله بإيدك، وتحط محطات المكافحة والمصايد على الحوائط وفي السقف بترقيم تلقائي، وتطلع تقرير PDF أو صورة جاهز للعميل.",
                        "TEMO helps you draw a site from above with the camera, fix it by hand, place pest-control stations and traps on walls and ceilings with automatic numbering, and export a PDF or image report ready for the client.",
                    ),
                    color = c.mut, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp),
                )
                Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Ic(TI.Shield, c.pri, 18.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(tr("كل البيانات على موبايلك بس. من غير حسابات ولا إنترنت.", "All data stays on your phone. No accounts, no internet."), color = c.ink, fontSize = 13.sp)
                }
                Text(tr("الإصدار 0.1.0", "Version 0.1.0"), color = c.mut, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
            }
        }
    }
    editType?.let { t -> TypeEditor(t, onDismiss = { editType = null }) { nt ->
        Repo.updateSettings { st -> st.copy(types = TypeKeys.map { k -> if (k == nt.key) nt else st.type(k) }) }
        editType = null
    } }
    editText?.let { (key, v0) ->
        var v by remember(key) { mutableStateOf(v0) }
        AlertDialog(
            onDismissRequest = { editText = null },
            title = { Text(if (key == "company") tr("اسم الشركة", "Company name") else tr("اسم الفني", "Technician")) },
            text = { TField(v, { v = it }, "") },
            confirmButton = {
                TextButton({
                    Repo.updateSettings { if (key == "company") it.copy(companyName = v.trim()) else it.copy(technician = v.trim()) }
                    editText = null
                }) { Text(tr("تم", "Done"), color = c.pri) }
            },
            dismissButton = { TextButton({ editText = null }) { Text(tr("إلغاء", "Cancel"), color = c.mut) } },
            containerColor = c.card, titleContentColor = c.ink, textContentColor = c.mut,
        )
    }
}

/** Letter (1–2 characters) and one of six geometric shapes, hollow or solid. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TypeEditor(t0: ItemType, onDismiss: () -> Unit, onDone: (ItemType) -> Unit) {
    val c = LocalColors.current
    val ar = LocalAr.current
    var t by remember { mutableStateOf(t0) }
    val shapeNames = mapOf(
        "square" to tr("مربع", "Square"), "circle" to tr("دائرة", "Circle"), "triangle" to tr("مثلث", "Triangle"),
        "diamond" to tr("معيّن", "Diamond"), "hexagon" to tr("سداسي", "Hexagon"), "pentagon" to tr("خماسي", "Pentagon"),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(typeName(t0.key, ar)) },
        text = {
            Column {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.sec).padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    ShapeGlyph(t, 30.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("${t.letter}1  ${t.letter}2  ${t.letter}3", color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(12.dp))
                Text(tr("الحرف", "Letter"), color = c.mut, fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                TField(t.letter, { s -> val f = s.filter { it.isLetter() }.take(2).uppercase(); if (f.isNotEmpty()) t = t.copy(letter = f) }, "A")
                Spacer(Modifier.height(12.dp))
                Text(tr("الشكل", "Shape"), color = c.mut, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 3) {
                    for (sh in Shapes.all) {
                        val on = sh == t.shape
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                .background(if (on) c.on else SolidColor(c.sec))
                                .border(0.5.dp, c.line, RoundedCornerShape(12.dp))
                                .clickable { t = t.copy(shape = sh) }
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            ShapeGlyph(t.copy(shape = sh), 22.dp, if (on) c.onPri else c.pri)
                            Text(shapeNames.getValue(sh), color = if (on) c.onPri else c.ink, fontSize = 11.sp, maxLines = 1, modifier = Modifier.padding(top = 3.dp))
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Segmented(listOf(tr("مفرغ", "Outline"), tr("مصمت", "Solid")), if (t.solid) 1 else 0, Modifier.fillMaxWidth()) { t = t.copy(solid = it == 1) }
            }
        },
        confirmButton = { TextButton({ onDone(t) }) { Text(tr("تم", "Done"), color = c.pri) } },
        dismissButton = { TextButton(onDismiss) { Text(tr("إلغاء", "Cancel"), color = c.mut) } },
        containerColor = c.card, titleContentColor = c.ink, textContentColor = c.mut,
    )
}
