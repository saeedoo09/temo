package com.temo.app.render

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.temo.app.model.Item
import com.temo.app.model.ItemType
import com.temo.app.model.Project
import com.temo.app.model.TypeKeys
import com.temo.app.model.count
import com.temo.app.model.places
import com.temo.app.model.totalWallLength
import com.temo.app.ui.sideName
import com.temo.app.ui.typeName
import java.io.File
import java.text.DateFormat
import java.util.Date

/** Draws the survey report on a page of 595 × 842 units (A4 in points). */
class ReportRenderer(
    private val p: Project,
    private val types: List<ItemType>,
    private val hidden: Set<String>,
    private val ar: Boolean,
) {
    companion object {
        const val W = 595f
        const val H = 842f
        private const val M = 32f
        private val INK = Color.parseColor("#14211A")
        private val MUT = Color.parseColor("#56685D")
        private val PRI = Color.parseColor("#2E7D5B")
        private val LINE = Color.parseColor("#DCE5DE")
        private val SOFT = Color.parseColor("#EEF4EF")
    }

    private fun tr(a: String, e: String) = if (ar) a else e
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT }
    private val bold = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 0.8f; color = LINE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    /** x for a column measured from the reading start (left in English, right in Arabic). */
    private fun sx(x: Float) = if (ar) W - x else x
    private val startAlign get() = if (ar) Paint.Align.RIGHT else Paint.Align.LEFT
    private val endAlign get() = if (ar) Paint.Align.LEFT else Paint.Align.RIGHT

    private fun t(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, align: Paint.Align, b: Boolean = false, maxW: Float = 9999f) {
        val pt = if (b) bold else text
        pt.textSize = size; pt.color = color; pt.textAlign = align
        var str = s
        if (pt.measureText(str) > maxW) {
            while (str.isNotEmpty() && pt.measureText("$str…") > maxW) str = str.dropLast(1)
            str = "$str…"
        }
        c.drawText(str, x, y, pt)
    }

    private fun logo(path: String?): Bitmap? = path?.let { runCatching { BitmapFactory.decodeFile(it) }.getOrNull() }

    private fun drawLogo(c: Canvas, bmp: Bitmap?, name: String, left: Boolean) {
        val boxW = 70f; val boxH = 40f
        var nameX = if (left) M else W - M
        if (bmp != null) {
            val k = minOf(boxW / bmp.width, boxH / bmp.height)
            val w = bmp.width * k; val h = bmp.height * k
            val x = if (left) M else W - M - w
            c.drawBitmap(bmp, null, RectF(x, M, x + w, M + h), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            nameX = if (left) x + w + 8f else x - 8f
        }
        if (name.isNotBlank()) t(c, name, nameX, M + 24f, 11f, INK, if (left) Paint.Align.LEFT else Paint.Align.RIGHT, b = true, maxW = 150f)
    }

    fun drawPage1(c: Canvas) {
        c.drawColor(Color.WHITE)
        // Company top-left, site top-right, whatever the language.
        drawLogo(c, logo(p.companyLogo), p.company, left = true)
        drawLogo(c, logo(p.siteLogo), p.site, left = false)
        var y = 100f
        t(c, p.name, W / 2, y, 19f, INK, Paint.Align.CENTER, b = true, maxW = W - 2 * M)
        y += 17f
        val sub = listOfNotNull(
            DateFormat.getDateInstance(DateFormat.LONG).format(Date(p.createdAt)),
            p.technician.takeIf { it.isNotBlank() }?.let { tr("الفني: $it", "Technician: $it") },
        ).joinToString("  ·  ")
        t(c, sub, W / 2, y, 10f, MUT, Paint.Align.CENTER)
        // Plan
        val box = RectF(M, 130f, W - M, 520f)
        fill.color = Color.parseColor("#FAFCFA")
        c.drawRoundRect(box, 10f, 10f, fill)
        c.drawRoundRect(box, 10f, 10f, stroke)
        c.save()
        c.clipRect(box)
        c.translate(box.left, box.top)
        val painter = PlanPainter(0.9f)
        val v = PlanPainter.fitPlan(p.plan, box.width(), box.height(), 26f)
        val cols = PlanColors(INK, Color.parseColor("#8A9A90"), INK, MUT, PRI, Color.WHITE, PRI)
        painter.draw(c, p.plan, v, types, cols, ar, hidden, showLengths = true)
        c.restore()
        // Legend: only the checked types that are on the plan.
        y = 545f
        val shown = TypeKeys.filter { it !in hidden && p.plan.count(it) > 0 }
        var x = M
        val legendPaint = PlanPainter(1f)
        if (shown.isNotEmpty()) {
            t(c, tr("مفتاح الخريطة", "Legend"), sx(M), y, 11f, INK, startAlign, b = true)
            y += 18f
            val colW = (W - 2 * M) / 2f
            shown.forEachIndexed { i, k ->
                val tp = types.first { it.key == k }
                val cx = M + (i % 2) * colW
                val cy = y + (i / 2) * 20f
                val gx = sx(cx + 7f)
                legendPaint.drawShape(c, tp, gx, cy - 4f, 12f, PRI, Color.WHITE)
                t(c, "${tp.letter} — ${typeName(k, ar)}", sx(cx + 20f), cy, 10.5f, INK, startAlign, maxW = colW - 30f)
            }
            y += ((shown.size + 1) / 2) * 20f + 8f
        }
        x = M
        // Summary
        val stats = listOf(
            tr("الأماكن", "Places") to p.plan.places().toString(),
            tr("الحوائط", "Walls") to p.plan.walls.size.toString(),
            tr("إجمالي أطوال الحوائط", "Total wall length") to fmtM(p.plan.totalWallLength(), ar),
            tr("إجمالي العناصر", "Total items") to p.plan.items.count { it.type !in hidden }.toString(),
        )
        val sw = (W - 2 * M - 3 * 8f) / 4f
        stats.forEachIndexed { i, (k, v2) ->
            val bx = if (ar) W - M - (i + 1) * sw - i * 8f else x + i * (sw + 8f)
            val r = RectF(bx, y, bx + sw, y + 44f)
            fill.color = SOFT
            c.drawRoundRect(r, 8f, 8f, fill)
            t(c, v2, r.centerX(), y + 20f, 13f, INK, Paint.Align.CENTER, b = true, maxW = sw - 8f)
            t(c, k, r.centerX(), y + 35f, 8.5f, MUT, Paint.Align.CENTER, maxW = sw - 8f)
        }
        y += 60f
        // Counts table
        if (shown.isNotEmpty()) {
            val heads = listOf(tr("النوع", "Type"), sideName(Item.IN, ar), sideName(Item.OUT, ar), sideName(Item.CEILING, ar), tr("الإجمالي", "Total"))
            val colX = floatArrayOf(M + 8f, 330f, 395f, 460f, 525f)
            fill.color = SOFT
            c.drawRoundRect(RectF(M, y, W - M, y + 20f), 6f, 6f, fill)
            heads.forEachIndexed { i, h ->
                if (i == 0) t(c, h, sx(colX[0]), y + 14f, 9.5f, MUT, startAlign, b = true)
                else t(c, h, sx(colX[i]), y + 14f, 9.5f, MUT, Paint.Align.CENTER, b = true)
            }
            y += 20f
            for (k in shown) {
                val tp = types.first { it.key == k }
                legendPaint.drawShape(c, tp, sx(colX[0] + 5f), y + 11f, 10f, PRI, Color.WHITE)
                t(c, "${tp.letter} · ${typeName(k, ar)}", sx(colX[0] + 16f), y + 15f, 10f, INK, startAlign, maxW = 250f)
                listOf(Item.IN, Item.OUT, Item.CEILING).forEachIndexed { j, s ->
                    val n = p.plan.count(k, s)
                    t(c, if (n == 0) "–" else "$n", sx(colX[j + 1]), y + 15f, 10f, if (n == 0) MUT else INK, Paint.Align.CENTER)
                }
                t(c, "${p.plan.count(k)}", sx(colX[4]), y + 15f, 10f, PRI, Paint.Align.CENTER, b = true)
                y += 21f
                c.drawLine(M, y, W - M, y, stroke)
            }
        }
        footer(c)
    }

    /** Second PDF page: every item number and every wall length. */
    fun drawPage2(c: Canvas) {
        c.drawColor(Color.WHITE)
        var y = M + 10f
        t(c, tr("قائمة العناصر", "Item list"), sx(M), y, 13f, INK, startAlign, b = true)
        y += 18f
        val items = p.plan.items.filter { it.type !in hidden }.sortedWith(compareBy({ TypeKeys.indexOf(it.type) }, { it.number }))
        val colW = (W - 2 * M) / 4f
        items.forEachIndexed { i, it ->
            val tp = types.first { tt -> tt.key == it.type }
            val cx = M + (i % 4) * colW
            val cy = y + (i / 4) * 16f
            t(c, "${tp.letter}${it.number}  ${sideName(it.side, ar)}", sx(cx), cy, 9.5f, INK, startAlign, maxW = colW - 6f)
        }
        y += ((items.size + 3) / 4) * 16f + 20f
        t(c, tr("أطوال الحوائط", "Wall lengths"), sx(M), y, 13f, INK, startAlign, b = true)
        y += 18f
        p.plan.walls.forEachIndexed { i, w ->
            val cx = M + (i % 4) * colW
            val cy = y + (i / 4) * 16f
            if (cy < H - 50f) t(c, "${i + 1}.  ${fmtM(w.length, ar)}", sx(cx), cy, 9.5f, INK, startAlign, maxW = colW - 6f)
        }
        footer(c)
    }

    private fun footer(c: Canvas) {
        c.drawLine(M, H - 34f, W - M, H - 34f, stroke)
        t(c, "TEMO · Make it easy for you", sx(M), H - 20f, 8.5f, MUT, startAlign)
        t(c, DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date()), sx(W - M), H - 20f, 8.5f, MUT, endAlign)
    }

    fun bitmap(scale: Float): Bitmap {
        val bmp = Bitmap.createBitmap((W * scale).toInt(), (H * scale).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(scale, scale)
        drawPage1(c)
        return bmp
    }

    fun pdf(file: File) {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(W.toInt(), H.toInt(), 1).create())
        drawPage1(page.canvas)
        doc.finishPage(page)
        if (p.plan.items.any { it.type !in hidden } || p.plan.walls.isNotEmpty()) {
            val p2 = doc.startPage(PdfDocument.PageInfo.Builder(W.toInt(), H.toInt(), 2).create())
            drawPage2(p2.canvas)
            doc.finishPage(p2)
        }
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
    }
}

object Exporter {
    private fun safeName(s: String) = s.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60).ifBlank { "TEMO" }

    fun make(ctx: Context, p: Project, types: List<ItemType>, hidden: Set<String>, ar: Boolean, pdf: Boolean): File {
        val dir = File(ctx.cacheDir, "exports").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val r = ReportRenderer(p, types, hidden, ar)
        val f = File(dir, "${safeName(p.name)}.${if (pdf) "pdf" else "png"}")
        if (pdf) r.pdf(f) else {
            val bmp = r.bitmap(4f) // 2380 × 3368 px
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bmp.recycle()
        }
        return f
    }

    fun share(ctx: Context, f: File) {
        val uri: Uri = FileProvider.getUriForFile(ctx, "com.temo.app.files", f)
        val mime = if (f.extension == "pdf") "application/pdf" else "image/png"
        val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, f.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Copies the file to Downloads (PDF) or Pictures/TEMO (image). Android 10+ only. */
    fun saveToDevice(ctx: Context, f: File): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val pdf = f.extension == "pdf"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, f.name)
            put(MediaStore.MediaColumns.MIME_TYPE, if (pdf) "application/pdf" else "image/png")
            put(MediaStore.MediaColumns.RELATIVE_PATH, if (pdf) Environment.DIRECTORY_DOWNLOADS + "/TEMO" else Environment.DIRECTORY_PICTURES + "/TEMO")
        }
        val col = if (pdf) MediaStore.Downloads.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val uri = ctx.contentResolver.insert(col, values) ?: return false
        ctx.contentResolver.openOutputStream(uri)?.use { out -> f.inputStream().use { it.copyTo(out) } } ?: return false
        return true
    }
}

