package com.calmtv.app.ui.theme

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import com.calmtv.app.data.Texture
import kotlin.math.roundToInt

/** A soft elliptical light. Position and radii are fractions of the page, as in the design's CSS. */
private class Glow(val rx: Float, val ry: Float, val x: Float, val y: Float, val color: Color, val reach: Float)

private fun DrawScope.glow(g: Glow) = withTransform({
    translate(g.x * size.width, g.y * size.height)
    scale(g.rx * size.width / 100f, g.ry * size.height / 100f, Offset.Zero)
}) {
    drawCircle(
        Brush.radialGradient(0f to g.color, g.reach to g.color.copy(alpha = 0f), center = Offset.Zero, radius = 100f),
        radius = 100f * g.reach, center = Offset.Zero,
    )
}

/** Paints the chosen background: page colour, two coloured lights and a fine pattern. */
fun Modifier.velvetWallpaper(texture: Texture, v: VelvetColors): Modifier = drawWithCache {
    val d = v.dark
    val red = v.accent
    val blue = if (d) Color(0xFF38BDF8) else Color(0xFF0284C7)
    val ink = if (d) Color.White else Color(0xFF0F172A)

    val glows = when (texture) {
        Texture.WAVES -> listOf(
            Glow(1.05f, 0.58f, 0.10f, 0f, red.copy(alpha = if (d) 0.20f else 0.11f), 0.62f),
            Glow(0.95f, 0.55f, 0.95f, 1f, blue.copy(alpha = if (d) 0.13f else 0.10f), 0.60f),
        )
        Texture.WEAVE -> listOf(Glow(1.10f, 0.52f, 0.5f, -0.10f, red.copy(alpha = if (d) 0.18f else 0.10f), 0.64f))
        Texture.PRISM -> listOf(
            Glow(1.00f, 0.60f, 0.88f, 0.08f, blue.copy(alpha = if (d) 0.14f else 0.10f), 0.58f),
            Glow(0.95f, 0.58f, 0.12f, 0.96f, red.copy(alpha = if (d) 0.14f else 0.10f), 0.60f),
        )
        Texture.SPOTLIGHT -> listOf(
            Glow(0.80f, 0.55f, 0.18f, 0.12f, red.copy(alpha = if (d) 0.24f else 0.14f), 0.65f),
            Glow(0.75f, 0.55f, 0.86f, 0.88f, blue.copy(alpha = if (d) 0.18f else 0.12f), 0.65f),
        )
    }

    val ribbons = if (texture == Texture.WAVES) {
        val ys = floatArrayOf(40f, 82f, 124f, 166f)
        val colors = listOf(
            ink.copy(alpha = if (d) 0.09f else 0.08f), red.copy(alpha = if (d) 0.16f else 0.14f),
            ink.copy(alpha = 0.07f), blue.copy(alpha = if (d) 0.13f else 0.12f),
        )
        ys.indices.map { i -> wavePath(ys[i]) to colors[i] }
    } else emptyList()

    val pattern = when (texture) {
        Texture.WAVES -> null
        Texture.WEAVE -> tile(16f) { u ->
            fun line(c: Color, x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(c, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), u)
            val a = ink.copy(alpha = if (d) 0.085f else 0.08f)
            val b = red.copy(alpha = 0.08f)
            line(a, 0f, 16f, 16f, 0f); line(a, -4f, 4f, 4f, -4f); line(a, 12f, 20f, 20f, 12f)
            line(b, 0f, 0f, 16f, 16f); line(b, 12f, -4f, 20f, 4f); line(b, -4f, 12f, 4f, 20f)
        }
        Texture.PRISM -> tile(24f) { u ->
            val p = Path().apply { moveTo(12 * u, 0f); lineTo(24 * u, 12 * u); lineTo(12 * u, 24 * u); lineTo(0f, 12 * u); close() }
            drawPath(p, ink.copy(alpha = if (d) 0.09f else 0.085f), style = Stroke(u))
            drawCircle(red.copy(alpha = if (d) 0.28f else 0.24f), 1.3f * u, Offset(12 * u, 12 * u))
        }
        Texture.SPOTLIGHT -> tile(20f) { u ->
            fun dot(c: Color, x: Float, y: Float, r: Float) = drawCircle(c, r * u, Offset(x * u, y * u))
            dot(ink.copy(alpha = if (d) 0.085f else 0.08f), 3f, 4f, 1f)
            dot(ink.copy(alpha = if (d) 0.07f else 0.065f), 13f, 7f, 0.9f)
            dot(ink.copy(alpha = if (d) 0.08f else 0.075f), 8f, 15f, 1f)
            dot(red.copy(alpha = 0.18f), 17f, 16f, 0.8f)
        }
    }

    val stroke = Stroke(1.5.dp.toPx())
    val step = 220.dp.toPx()
    onDrawBehind {
        drawRect(v.base)
        // Later CSS layers sit underneath, so the pattern goes first and the lights on top.
        pattern?.let { drawRect(it) }
        if (ribbons.isNotEmpty()) {
            var top = 0f
            while (top < size.height) {
                ribbons.forEach { (path, color) ->
                    withTransform({ translate(0f, top) }) { drawPath(path, color, style = stroke) }
                }
                top += step
            }
        }
        glows.forEach { glow(it) }
    }
}

/** The design's ribbon, continued with its natural 240dp period so there is no seam on wide screens. */
private fun CacheDrawScope.wavePath(y: Float): Path {
    val u = 1.dp.toPx()
    return Path().apply {
        var x = -20f
        moveTo(x * u, y * u)
        while (x * u < size.width) {
            cubicTo((x + 80) * u, (y - 40) * u, (x + 160) * u, (y + 40) * u, (x + 240) * u, y * u)
            x += 240f
        }
    }
}

/** Renders one pattern cell to a bitmap and repeats it, so a full page is a single draw. */
private fun CacheDrawScope.tile(cellDp: Float, draw: DrawScope.(unit: Float) -> Unit): ShaderBrush {
    val px = cellDp.dp.toPx().roundToInt().coerceAtLeast(1)
    val bitmap = ImageBitmap(px, px)
    CanvasDrawScope().draw(this, layoutDirection, Canvas(bitmap), Size(px.toFloat(), px.toFloat())) { draw(px / cellDp) }
    return ShaderBrush(ImageShader(bitmap, TileMode.Repeated, TileMode.Repeated))
}
