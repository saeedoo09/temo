package com.temo.app.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import com.temo.app.data.Repo
import kotlin.math.max
import kotlin.math.sqrt

object Logos {
    /** Loads a picked image, shrinks it, optionally removes its background, and stores it as PNG. */
    fun import(ctx: Context, uri: Uri, removeBg: Boolean): String? = runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        var sample = 1
        while (max(opts.outWidth, opts.outHeight) / sample > 1400) sample *= 2
        val raw = ctx.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val k = 900f / max(raw.width, raw.height)
        val bmp = if (k < 1f) Bitmap.createScaledBitmap(raw, (raw.width * k).toInt(), (raw.height * k).toInt(), true) else raw
        val out = if (removeBg) removeBackground(bmp) else bmp
        Repo.saveImage(out, "logo")
    }.getOrNull()

    /**
     * Treats the colour along the image border as background: floods inward from every edge pixel
     * through similar colours, makes them transparent, softens the edge and trims empty margins.
     */
    fun removeBackground(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.copy(Bitmap.Config.ARGB_8888, false).getPixels(px, 0, w, 0, 0, w, h)
        // Already transparent around the edges: nothing to do but trim.
        val edge = ArrayList<Int>()
        for (x in 0 until w) { edge += px[x]; edge += px[(h - 1) * w + x] }
        for (y in 0 until h) { edge += px[y * w]; edge += px[y * w + w - 1] }
        val transparentEdge = edge.count { Color.alpha(it) < 20 } > edge.size / 2
        if (!transparentEdge) {
            // Background = median of edge colours.
            val r = edge.map { Color.red(it) }.sorted()[edge.size / 2]
            val g = edge.map { Color.green(it) }.sorted()[edge.size / 2]
            val b = edge.map { Color.blue(it) }.sorted()[edge.size / 2]
            fun d(c: Int): Float {
                val dr = (Color.red(c) - r).toFloat(); val dg = (Color.green(c) - g).toFloat(); val db = (Color.blue(c) - b).toFloat()
                return sqrt(dr * dr + dg * dg + db * db)
            }
            val tol = 48f
            val bg = BooleanArray(w * h)
            val stack = IntArray(w * h)
            var sp = 0
            fun push(i: Int) { if (!bg[i] && d(px[i]) < tol) { bg[i] = true; stack[sp++] = i } }
            for (x in 0 until w) { push(x); push((h - 1) * w + x) }
            for (y in 0 until h) { push(y * w); push(y * w + w - 1) }
            while (sp > 0) {
                val i = stack[--sp]
                val x = i % w; val y = i / w
                if (x > 0) push(i - 1)
                if (x < w - 1) push(i + 1)
                if (y > 0) push(i - w)
                if (y < h - 1) push(i + w)
            }
            for (i in px.indices) {
                if (bg[i]) px[i] = 0
                else {
                    // Pixels touching the background fade by how close they are to its colour.
                    val x = i % w; val y = i / w
                    val near = (x > 0 && bg[i - 1]) || (x < w - 1 && bg[i + 1]) || (y > 0 && bg[i - w]) || (y < h - 1 && bg[i + w])
                    if (near) {
                        val a = ((d(px[i]) / (tol * 2f)).coerceIn(0.25f, 1f) * Color.alpha(px[i])).toInt()
                        px[i] = (a shl 24) or (px[i] and 0xFFFFFF)
                    }
                }
            }
        }
        var minX = w; var minY = h; var maxX = -1; var maxY = -1
        for (y in 0 until h) for (x in 0 until w) if (Color.alpha(px[y * w + x]) > 24) {
            if (x < minX) minX = x; if (x > maxX) maxX = x
            if (y < minY) minY = y; if (y > maxY) maxY = y
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        if (maxX < minX) return src // everything looked like background; keep the original
        return Bitmap.createBitmap(out, minX, minY, maxX - minX + 1, maxY - minY + 1)
    }
}
