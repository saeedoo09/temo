package com.temo.app.data

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.temo.app.model.AppSettings
import com.temo.app.model.Door
import com.temo.app.model.Item
import com.temo.app.model.Note
import com.temo.app.model.Plan
import com.temo.app.model.Project
import com.temo.app.model.V2
import com.temo.app.model.Wall
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/** All data lives in the app's private folder as JSON. Nothing leaves the phone. */
object Repo {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private lateinit var dir: File
    lateinit var imageDir: File
        private set

    val projects = mutableStateListOf<Project>()
    var settings by mutableStateOf(AppSettings())
        private set

    fun init(ctx: Context) {
        if (::dir.isInitialized) return
        dir = File(ctx.filesDir, "projects").apply { mkdirs() }
        imageDir = File(ctx.filesDir, "images").apply { mkdirs() }
        val sf = File(ctx.filesDir, "settings.json")
        if (sf.exists()) runCatching { settings = json.decodeFromString<AppSettings>(sf.readText()) }
        val loaded = dir.listFiles { f -> f.extension == "json" }.orEmpty()
            .mapNotNull { runCatching { json.decodeFromString<Project>(it.readText()) }.getOrNull() }
        projects.clear()
        projects += loaded.sortedByDescending { it.updatedAt }
        val first = File(ctx.filesDir, ".seeded")
        if (!first.exists()) {
            first.writeText("1")
            if (projects.isEmpty()) save(sample(ctx))
        }
        settingsFile = sf
    }

    private lateinit var settingsFile: File

    fun updateSettings(f: (AppSettings) -> AppSettings) {
        settings = f(settings)
        if (::settingsFile.isInitialized) runCatching { settingsFile.writeText(json.encodeToString(settings)) }
    }

    fun get(id: String): Project? = projects.firstOrNull { it.id == id }

    /** For screenshots: memory only, with the example survey. */
    fun initPreview(ar: Boolean) {
        projects.clear()
        projects += sampleProject(ar)
    }

    fun save(p: Project) {
        if (::dir.isInitialized) File(dir, "${p.id}.json").writeText(json.encodeToString(p))
        val i = projects.indexOfFirst { it.id == p.id }
        if (i >= 0) projects.removeAt(i)
        projects.add(0, p)
    }

    fun delete(p: Project) {
        File(dir, "${p.id}.json").delete()
        projects.removeAll { it.id == p.id }
    }

    fun newProjectId(): String = UUID.randomUUID().toString()

    fun saveImage(bmp: Bitmap, prefix: String, png: Boolean = true): String {
        val f = File(imageDir, "$prefix-${UUID.randomUUID()}.${if (png) "png" else "jpg"}")
        f.outputStream().use { bmp.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 90, it) }
        return f.absolutePath
    }

    /** The example office floor from the design: a corridor with a door at each end and sections off it. */
    private fun sample(ctx: Context): Project = sampleProject(ctx.resources.configuration.locales[0].language == "ar")

    fun sampleProject(ar: Boolean): Project {
        fun t(a: String, e: String) = if (ar) a else e
        var id = 1L
        fun w(ax: Float, ay: Float, bx: Float, by: Float) = Wall(id++, V2(ax, ay), V2(bx, by))
        val walls = listOf(
            w(0f, 0f, 16f, 0f), w(16f, 0f, 16f, 7f), w(16f, 7f, 0f, 7f), w(0f, 7f, 0f, 0f),
            w(0f, 4.5f, 16f, 4.5f), w(5f, 0f, 5f, 4.5f), w(10f, 0f, 10f, 4.5f),
        )
        val doors = listOf(
            Door(100, walls[3].id, 0.12f, 0.26f),
            Door(101, walls[1].id, 0.66f, 0.80f),
            Door(102, walls[4].id, 0.18f, 0.24f),
            Door(103, walls[4].id, 0.50f, 0.56f),
            Door(104, walls[4].id, 0.80f, 0.86f),
        )
        val items = listOf(
            Item(200, "L", 1, V2(2.5f, 4.5f), Item.IN),
            Item(201, "L", 2, V2(7.5f, 0f), Item.IN),
            Item(202, "L", 3, V2(13f, 4.5f), Item.IN),
            Item(203, "B", 1, V2(-0f, 2f), Item.OUT),
            Item(204, "B", 2, V2(16f, 2f), Item.OUT),
            Item(205, "F", 1, V2(8f, 7f), Item.OUT),
            Item(206, "G", 1, V2(3f, 2f), Item.CEILING),
            Item(207, "G", 2, V2(12.5f, 2.2f), Item.CEILING),
        )
        val notes = listOf(
            Note(300, t("قسم A", "Section A"), V2(2.5f, 1.2f), 13f, true, true),
            Note(301, t("قسم B", "Section B"), V2(7.5f, 1.2f), 13f, true, true),
            Note(302, t("قسم C", "Section C"), V2(13f, 1.2f), 13f, true, true),
            Note(303, t("الطرقة", "Corridor"), V2(8f, 5.9f), 13f, true, true),
        )
        val plan = Plan(walls, doors, items, notes)
        val now = System.currentTimeMillis()
        return Project(newProjectId(), t("مبنى إداري (مثال)", "Office building (example)"), t("الدور الأول", "First floor"),
            createdAt = now, updatedAt = now, plan = plan, original = plan)
    }
}
