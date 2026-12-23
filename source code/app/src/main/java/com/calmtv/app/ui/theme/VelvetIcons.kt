package com.calmtv.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The design's 24×24 rounded icon set. Icons the design doesn't have are drawn in the same style. */
object VelvetIcons {
    val Tv by icon { line(rect(3f, 6f, 18f, 12f, 2.5f)); line("M8 21h8m-4-3v3") }
    val Movie by icon { line(rect(3f, 5f, 18f, 14f, 2.5f)); line("M3 10h18M8 5l2 5m5-5 2 5") }
    val Series by icon { line(rect(4f, 8f, 16f, 12f, 2.5f)); line("M7 5h10M9 2.5h6") }
    val Hub by icon {
        line(rect(3f, 4f, 18f, 6f, 2f)); line(rect(3f, 14f, 18f, 6f, 2f))
        solid(circle(7f, 7f, 1.6f)); solid(circle(7f, 17f, 1.6f))
    }
    val Play by icon { solid("M7 5.2v13.6a0.9 0.9 0 0 0 1.38 0.76l10.6-6.8a0.9 0.9 0 0 0 0-1.52L8.38 4.44A0.9 0.9 0 0 0 7 5.2Z") }
    val Pause by icon { solid(rect(6f, 4.5f, 4.2f, 15f, 1.4f)); solid(rect(13.8f, 4.5f, 4.2f, 15f, 1.4f)) }
    val Plus by icon { line("M12 5v14M5 12h14") }
    val Check by icon { line("M5 12.5l4.5 4.5L19 7.5") }
    val Close by icon { line("M6 6l12 12M18 6L6 18") }
    val Search by icon { line(circle(11f, 11f, 7f)); line("M20 20l-3.8-3.8") }
    val Epg by icon { line("M4 7h10M4 12h16M4 17h12") }
    val ListView by icon {
        line("M9 7h11M9 12h11M9 17h11")
        solid(circle(5f, 7f, 1.6f)); solid(circle(5f, 12f, 1.6f)); solid(circle(5f, 17f, 1.6f))
    }
    val Restart by icon { line("M3 12a9 9 0 1 0 3-6.7L3 8"); line("M3 3v5h5") }
    private const val STAR = "M12 3.2l2.6 5.3 5.8 0.8-4.2 4.1 1 5.8L12 16.5l-5.2 2.7 1-5.8-4.2-4.1 5.8-0.8L12 3.2z"
    val Star by icon { solid(STAR) }
    val StarOutline by icon { line(STAR, 1.8f) }
    val Back by icon(mirror = true) { line("M15 6l-6 6 6 6") }
    val Fullscreen by icon { line("M4 9V5a1 1 0 0 1 1-1h4M20 9V5a1 1 0 0 0-1-1h-4M4 15v4a1 1 0 0 0 1 1h4M20 15v4a1 1 0 0 1-1 1h-4") }
    val Pip by icon { line(rect(3f, 5f, 18f, 14f, 2.5f)); solid(rect(11f, 11f, 7f, 5f, 1f)) }
    val Captions by icon { line(rect(3f, 5f, 18f, 14f, 2.5f)); line("M10.5 10.2a2 2 0 1 0 0 3.6M16.5 10.2a2 2 0 1 0 0 3.6") }
    val Sun by icon {
        line(circle(12f, 12f, 4f))
        line("M12 2.5v2M12 19.5v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2.5 12h2M19.5 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4")
    }
    val Volume by icon { line("M11 5.5 6.5 9H3v6h3.5l4.5 3.5V5.5Z"); line("M15.5 8.5a5 5 0 0 1 0 7") }
    val VolumeOff by icon { line("M11 5.5 6.5 9H3v6h3.5l4.5 3.5V5.5Z"); line("M15.5 9.5l5 5M20.5 9.5l-5 5") }
    val Rewind10 by icon { line("M4 12a8 8 0 1 0 2.34-5.66L4 8.7"); line("M4 4v4.7h4.7") }
    val Forward10 by icon { line("M20 12a8 8 0 1 1-2.34-5.66L20 8.7"); line("M20 4v4.7h-4.7") }
    val Previous by icon {
        solid("M18 6.2v11.6a0.9 0.9 0 0 1-1.4 0.75l-8.3-5.8a0.9 0.9 0 0 1 0-1.5l8.3-5.8A0.9 0.9 0 0 1 18 6.2Z"); line("M5.5 6v12")
    }
    val Next by icon {
        solid("M6 6.2v11.6a0.9 0.9 0 0 0 1.4 0.75l8.3-5.8a0.9 0.9 0 0 0 0-1.5l-8.3-5.8A0.9 0.9 0 0 0 6 6.2Z"); line("M18.5 6v12")
    }
    val Info by icon { line(circle(12f, 12f, 9f)); line("M12 11v5"); solid(circle(12f, 8f, 1.3f)) }
    val Edit by icon { line("M4 20h4L19 9a2.1 2.1 0 0 0 0-3l-1-1a2.1 2.1 0 0 0-3 0L4 16v4Z"); line("M13.5 6.5l4 4") }
    val Trash by icon { line("M4 7h16M9.5 7V4.5h5V7M6.5 7l0.8 12.5h9.4L17.5 7M10 11v5M14 11v5") }
    val Eye by icon { line("M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12Z"); line(circle(12f, 12f, 3f)) }
    val EyeOff by icon { line("M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12Z"); line("M4.5 4.5l15 15") }
    val Offline by icon { line("M4.5 9.5a11 11 0 0 1 15 0M7.5 13a6.6 6.6 0 0 1 9 0"); solid(circle(12f, 17.5f, 1.6f)); line("M4 4l16 16") }
}

/** [mirror] flips the icon in right-to-left languages. */
private fun icon(mirror: Boolean = false, block: ImageVector.Builder.() -> Unit): Lazy<ImageVector> =
    lazy(LazyThreadSafetyMode.NONE) { ImageVector.Builder("velvet", 24.dp, 24.dp, 24f, 24f, autoMirror = mirror).apply(block).build() }

private val Paint = SolidColor(Color.Black)

private fun ImageVector.Builder.line(d: String, width: Float = 2f) {
    addPath(addPathNodes(d), stroke = Paint, strokeLineWidth = width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
}

private fun ImageVector.Builder.solid(d: String) {
    addPath(addPathNodes(d), fill = Paint)
}

private fun rect(x: Float, y: Float, w: Float, h: Float, r: Float) =
    "M${x + r} ${y}h${w - 2 * r}a$r $r 0 0 1 $r ${r}v${h - 2 * r}a$r $r 0 0 1 ${-r} ${r}h${-(w - 2 * r)}a$r $r 0 0 1 ${-r} ${-r}v${-(h - 2 * r)}a$r $r 0 0 1 $r ${-r}Z"

private fun circle(cx: Float, cy: Float, r: Float) =
    "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0Z"
