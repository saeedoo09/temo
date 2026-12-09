package com.temo.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Line icons on a 24 grid, 1.8 stroke, round caps. Drawn for TEMO; no icon font needed. */
object TI {
    private fun icon(name: String, vararg d: String, filled: List<String> = emptyList()): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for (p in d) b.addPath(
            pathData = addPathNodes(p),
            stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        )
        for (p in filled) b.addPath(pathData = addPathNodes(p), fill = SolidColor(Color.Black))
        return b.build()
    }

    val History = icon("history", "M3.5 12a8.5 8.5 0 1 0 2.6-6.1", "M3.5 4.5v3.9h3.9", "M12 7.5V12l3 2")
    val Capture = icon("capture", "M4 8V6a2 2 0 0 1 2-2h2", "M16 4h2a2 2 0 0 1 2 2v2", "M20 16v2a2 2 0 0 1-2 2h-2", "M8 20H6a2 2 0 0 1-2-2v-2", "M12 8.5a3.5 3.5 0 1 0 0 7a3.5 3.5 0 1 0 0-7Z")
    val Settings = icon("settings", "M4 7h9", "M17 7h3", "M4 17h3", "M11 17h9", "M15 5v4", "M9 15v4")
    val Search = icon("search", "M10.5 4a6.5 6.5 0 1 0 0 13a6.5 6.5 0 1 0 0-13Z", "M15.5 15.5L20 20")
    val Plus = icon("plus", "M12 5v14", "M5 12h14")
    val Back = icon("back", "M14.5 5.5L8 12l6.5 6.5")
    val Close = icon("close", "M6 6l12 12", "M18 6L6 18")
    val Check = icon("check", "M5 12.5l4.5 4.5L19 7.5")
    val Share = icon("share", "M12 3.5v11", "M8 7.5l4-4 4 4", "M5.5 12v6.5a2 2 0 0 0 2 2h9a2 2 0 0 0 2-2V12")
    val Doc = icon("doc", "M7 3.5h7l4.5 4.5V19a1.5 1.5 0 0 1-1.5 1.5H7A1.5 1.5 0 0 1 5.5 19V5A1.5 1.5 0 0 1 7 3.5Z", "M13.5 3.5V8.5h5", "M8.5 13h7", "M8.5 16.5h5")
    val Image = icon("image", "M5 4.5h14a1.5 1.5 0 0 1 1.5 1.5v12a1.5 1.5 0 0 1-1.5 1.5H5A1.5 1.5 0 0 1 3.5 18V6A1.5 1.5 0 0 1 5 4.5Z", "M3.5 16l5-5 4 4 2.5-2.5 5 5", "M15.5 8.5a.6.6 0 1 0 0 .01")
    val Merge = icon("merge", "M6 4v4a4 4 0 0 0 4 4h4a4 4 0 0 1 4 4v4", "M18 4v4a4 4 0 0 1-2 3.5", "M15 17l3 3 3-3")
    val Trash = icon("trash", "M4.5 6.5h15", "M9.5 6.5V4.5h5v2", "M6.5 6.5l1 13h9l1-13", "M10.5 10.5v5.5", "M13.5 10.5v5.5")
    val Edit = icon("edit", "M15 4.5l4.5 4.5L9 19.5H4.5V15Z", "M12.5 7l4.5 4.5")
    val Undo = icon("undo", "M8.5 5.5L4.5 9.5l4 4", "M4.5 9.5h10a5 5 0 0 1 0 10H11")
    val Redo = icon("redo", "M15.5 5.5l4 4-4 4", "M19.5 9.5h-10a5 5 0 0 0 0 10H13")
    val Move = icon("move", "M12 3.5v17", "M3.5 12h17", "M9.5 6L12 3.5 14.5 6", "M9.5 18l2.5 2.5 2.5-2.5", "M6 9.5L3.5 12 6 14.5", "M18 9.5l2.5 2.5-2.5 2.5")
    val Wall = icon("wall", "M4.5 19.5V6.5h15v13", "M4.5 19.5h4", "M15.5 19.5h4")
    val Door = icon("door", "M5 20.5h14", "M7 20.5V4.5l9 1.5v14.5", "M13 12.5v.5")
    val Opening = icon("opening", "M3.5 12h5", "M15.5 12h5", "M8.5 9v6", "M15.5 9v6")
    val Text = icon("text", "M5 6.5V4.5h14v2", "M12 4.5v13", "M9 17.5h6", "M6 20.5h12")
    val Ruler = icon("ruler", "M3.5 15.5L15.5 3.5l5 5-12 12Z", "M7.5 11.5l2 2", "M10.5 8.5l2 2", "M13.5 5.5l2 2")
    val Pin = icon("pin", "M12 21s-6.5-5.6-6.5-11a6.5 6.5 0 0 1 13 0c0 5.4-6.5 11-6.5 11Z", "M12 7.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0-5Z")
    val Erase = icon("erase", "M8.5 19.5L3.5 14.5 13.5 4.5l7 7-8 8Z", "M8 10l7 7", "M8.5 19.5h11")
    val Corner = icon("corner", "M5 19V5h14", "M5 5l3 3")
    val Info = icon("info", "M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 1 0 0-17Z", "M12 11v5.5", "M12 7.8v.2")
    val Shield = icon("shield", "M12 3.5l7 3v5c0 4.5-3 7.8-7 9-4-1.2-7-4.5-7-9v-5Z", "M8.8 12l2.2 2.2 4.2-4.4")
    val Restore = icon("restore", "M4.5 12a7.5 7.5 0 1 0 2.2-5.3", "M4.5 4v3.5H8")
    val Copy = icon("copy", "M9 9h10.5v10.5H9Z", "M15 9V4.5H4.5V15H9")
    val Chevron = icon("chev", "M9.5 5.5L16 12l-6.5 6.5")
    val Layers = icon("layers", "M12 4l8.5 4.5L12 13 3.5 8.5Z", "M3.5 12.5L12 17l8.5-4.5", "M3.5 16.5L12 21l8.5-4.5")
    val Hand = icon("hand", "M8 12V5.5a1.5 1.5 0 0 1 3 0V11", "M11 10.5V4a1.5 1.5 0 0 1 3 0v6.5", "M14 10.5V5.5a1.5 1.5 0 0 1 3 0V14a6.5 6.5 0 0 1-6.5 6.5h-.5A6 6 0 0 1 5.3 17L3.6 13.2a1.5 1.5 0 0 1 2.6-1.4L8 14")
    val Flash = icon("flash", "M13 3L5.5 13.5H12L11 21l7.5-10.5H12Z")
    val Photo = icon("photo", "M4 8a2 2 0 0 1 2-2h2l1.5-2h5L16 6h2a2 2 0 0 1 2 2v9.5a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2Z", "M12 9.5a3.5 3.5 0 1 0 0 7a3.5 3.5 0 1 0 0-7Z")
    val Reset = icon("reset", "M19.5 12a7.5 7.5 0 1 1-2.2-5.3", "M19.5 4v3.5H16")
}

@Composable
fun Ic(v: ImageVector, tint: Color, size: Dp = 22.dp, modifier: Modifier = Modifier) {
    Image(v, null, modifier.size(size), colorFilter = ColorFilter.tint(tint))
}
