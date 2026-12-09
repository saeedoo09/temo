package com.temo.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.NightMode
import com.temo.app.data.Repo
import com.temo.app.ui.App
import com.temo.app.ui.DetailScreen
import com.temo.app.ui.EditorScreen
import com.temo.app.ui.ExportScreen
import com.temo.app.ui.Nav
import com.temo.app.ui.SettingsScreen
import com.temo.app.ui.TemoTheme
import com.temo.app.ui.SaveScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class ScreensTest(private val ar: Boolean, private val dark: Boolean) {
    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "ar={0},dark={1}")
        fun params() = listOf(arrayOf(true, false), arrayOf(true, true), arrayOf(false, false), arrayOf(false, true))
    }

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_6.copy(
            locale = if (ar) "ar" else "en",
            nightMode = if (dark) NightMode.NIGHT else NightMode.NOTNIGHT,
        ),
        maxPercentDifference = 100.0,
    )

    private val registryOwner = object : androidx.activity.result.ActivityResultRegistryOwner {
        override val activityResultRegistry = object : androidx.activity.result.ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: androidx.activity.result.contract.ActivityResultContract<I, O>, input: I, options: androidx.core.app.ActivityOptionsCompat?) {}
        }
    }

    private fun shot(content: @Composable () -> Unit) {
        Repo.initPreview(ar)
        paparazzi.snapshot {
            TemoTheme {
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (ar) LayoutDirection.Rtl else LayoutDirection.Ltr,
                    androidx.activity.compose.LocalActivityResultRegistryOwner provides registryOwner,
                ) { content() }
            }
        }
    }

    @Test fun history() = shot { App() }
    @Test fun detail() = shot { DetailScreen(Nav(), Repo.projects.first().id) }
    @Test fun editor() = shot { EditorScreen(Nav(), Repo.projects.first().id) }
    @Test fun export() = shot { ExportScreen(Nav(), Repo.projects.first().id) }
    @Test fun settings() = shot { SettingsScreen() }
    @Test fun save() = shot { SaveScreen(Nav(), Repo.projects.first().plan) }
}

class ReportTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6, maxPercentDifference = 100.0)

    @Test fun report() {
        for (ar in listOf(true, false)) {
            val p = Repo.sampleProject(ar).copy(company = if (ar) "شركة المثال" else "Example Co.", technician = if (ar) "أحمد" else "Ahmed")
            val r = com.temo.app.render.ReportRenderer(p, Repo.settings.types, emptySet(), ar)
            java.io.File("build/report_${if (ar) "ar" else "en"}.png").outputStream().use { r.bitmap(2f).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            val b2 = android.graphics.Bitmap.createBitmap(1190, 1684, android.graphics.Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(b2); c.scale(2f, 2f); r.drawPage2(c)
            java.io.File("build/report2_${if (ar) "ar" else "en"}.png").outputStream().use { b2.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            val hidden = com.temo.app.render.ReportRenderer(p, Repo.settings.types, setOf("G", "F"), ar)
            java.io.File("build/report_hidden_${if (ar) "ar" else "en"}.png").outputStream().use { hidden.bitmap(1f).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
