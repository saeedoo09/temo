package com.temo.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.temo.app.data.Repo
import com.temo.app.model.Plan
import com.temo.app.model.Project
import com.temo.app.render.Logos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** After capture: name the survey and add optional logos. Company sits top-left, site top-right. */
@Composable
fun SaveScreen(nav: Nav, plan: Plan) {
    val c = LocalColors.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val st = Repo.settings
    var name by remember { mutableStateOf("") }
    var site by remember { mutableStateOf("") }
    var company by remember { mutableStateOf(st.companyName) }
    var tech by remember { mutableStateOf(st.technician) }
    var siteLogo by remember { mutableStateOf<String?>(null) }
    var companyLogo by remember { mutableStateOf(st.companyLogo) }
    var removeBg by remember { mutableStateOf(st.removeLogoBg) }
    var busy by remember { mutableStateOf<String?>(null) }
    var target by remember { mutableStateOf("site") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val which = target
            busy = which
            scope.launch {
                val path = withContext(Dispatchers.Default) { Logos.import(ctx, uri, removeBg) }
                if (which == "site") siteLogo = path else companyLogo = path
                busy = null
            }
        }
    }
    val defaultName = tr("معاينة ", "Survey ") + fmtDate(System.currentTimeMillis())
    fun save() {
        val now = System.currentTimeMillis()
        val p = Project(
            Repo.newProjectId(), name.trim().ifBlank { site.trim().ifBlank { defaultName } }, site.trim(), company.trim(), tech.trim(),
            now, now, plan, plan, siteLogo, companyLogo,
        )
        Repo.save(p)
        if (st.companyName.isBlank() && company.isNotBlank()) Repo.updateSettings { it.copy(companyName = company.trim(), companyLogo = it.companyLogo ?: companyLogo) }
        nav.home(0)
        nav.push(Screen.Detail(p.id))
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Header(tr("حفظ المعاينة", "Save survey"), onBack = { nav.pop() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            TCard { PlanView(plan, Modifier.fillMaxWidth().aspectRatio(1.6f)) }
            SectionTitle(tr("اللوجوهات (اختياري)", "Logos (optional)"))
            run {
                // Fixed sides: company on the left, site on the right, in any language.
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LogoBox(tr("لوجو الشركة", "Company logo"), tr("فوق شمال", "Top left"), companyLogo, busy == "company", Modifier.weight(1f)) {
                            target = "company"; picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                        LogoBox(tr("لوجو الموقع", "Site logo"), tr("فوق يمين", "Top right"), siteLogo, busy == "site", Modifier.weight(1f)) {
                            target = "site"; picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            TCard { SetRow(tr("قص الخلفية تلقائي", "Remove background"), tr("يفضل اللوجو بس", "Keeps only the logo")) { IosSwitch(removeBg, { removeBg = it }) } }
            SectionTitle(tr("البيانات", "Details"))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TField(name, { name = it }, tr("اسم المعاينة", "Survey name"))
                TField(site, { site = it }, tr("اسم الموقع", "Site name"))
                TField(company, { company = it }, tr("اسم الشركة", "Company name"))
                TField(tech, { tech = it }, tr("اسم الفني", "Technician"))
            }
            Spacer(Modifier.height(20.dp))
        }
        PrimaryButton(tr("حفظ", "Save"), Modifier.fillMaxWidth().padding(16.dp), icon = TI.Check, enabled = busy == null) { save() }
    }
}

@Composable
private fun LogoBox(title: String, where: String, path: String?, busy: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalColors.current
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(c.card).border(0.5.dp, c.line, RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(10.dp)).background(c.sec), contentAlignment = Alignment.Center) {
            when {
                busy -> CircularProgressIndicator(color = c.pri, strokeWidth = 2.dp)
                path != null -> LogoThumb(path, "")
                else -> Ic(TI.Plus, c.pri, 24.dp)
            }
        }
        Text(title, color = c.ink, fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.padding(top = 8.dp))
        Text(where, color = c.mut, fontSize = 11.sp, maxLines = 1)
    }
}

