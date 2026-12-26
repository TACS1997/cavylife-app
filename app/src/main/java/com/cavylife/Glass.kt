package com.cavylife

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.PI
import kotlin.math.sin

private const val INK = 0xFF2B2118.toInt()

/** A cute glass with a face, filled to [fill] (0..1) with gently waving water. [t] is the wave phase 0..1. */
fun drawGlass(c: Canvas, size: Float, fill: Float, t: Float, plus: Boolean = false, face: Boolean = true) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val f = fill.coerceIn(0f, 1f)
    c.save()
    c.scale(size, size)
    val glass = Path().apply {
        moveTo(0.16f, 0.10f); lineTo(0.84f, 0.10f)
        lineTo(0.76f, 0.84f); quadTo(0.75f, 0.94f, 0.65f, 0.94f)
        lineTo(0.35f, 0.94f); quadTo(0.25f, 0.94f, 0.24f, 0.84f); close()
    }
    p.color = 0x40BFE3F7; c.drawPath(glass, p)

    // Water: from the bottom up to the fill level, top edge waving.
    if (f > 0f) {
        c.save(); c.clipPath(glass)
        val top = 0.94f - f * 0.80f
        val amp = if (f >= 1f) 0.012f else 0.02f
        val ph = 2 * PI.toFloat() * t
        // One fixed gradient for the whole glass, so the water keeps the same blue at every level (a full glass was washed out).
        p.color = 0xFFFFFFFF.toInt() // opaque: the glass colour before had 25% alpha, which the water inherited (pale, odd full glass)
        p.shader = LinearGradient(0f, 0.14f, 0f, 0.94f, 0xFF8FD8FA.toInt(), 0xFF3A8FE0.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(Path().apply {
            moveTo(0f, 1f); lineTo(0f, top)
            var x = 0f
            while (x <= 1f) { lineTo(x, top + amp * sin(ph + x * 9f)); x += 0.05f }
            lineTo(1f, top); lineTo(1f, 1f); close()
        }, p)
        p.shader = null
        p.color = 0x99FFFFFF.toInt() // bubbles drift up with the wave
        if (f > 0.15f) {
            c.drawCircle(0.62f, 0.86f - 0.04f * ((t * 2) % 1f), 0.022f, p)
            c.drawCircle(0.54f, (0.80f - 0.06f * t).coerceAtLeast(top + 0.04f), 0.015f, p)
        }
        c.restore()
    }

    // Outline + shine
    p.style = Paint.Style.STROKE; p.strokeWidth = 0.045f; p.strokeJoin = Paint.Join.ROUND; p.strokeCap = Paint.Cap.ROUND
    p.color = 0xFF5E9BC4.toInt(); c.drawPath(glass, p)
    p.color = 0xCCFFFFFF.toInt(); p.strokeWidth = 0.04f
    c.drawLine(0.27f, 0.22f, 0.31f, 0.62f, p)
    p.style = Paint.Style.FILL

    // Face: sad when nearly empty, smiling otherwise, beaming and blushing when full (none in serious mode).
    if (face) {
    p.color = INK
    c.drawCircle(0.40f, 0.52f, 0.035f, p); c.drawCircle(0.60f, 0.52f, 0.035f, p)
    p.color = 0xFFFFFFFF.toInt()
    c.drawCircle(0.41f, 0.505f, 0.012f, p); c.drawCircle(0.61f, 0.505f, 0.012f, p)
    p.color = 0x88F2A0B0.toInt()
    c.drawCircle(0.34f, 0.60f, 0.035f, p); c.drawCircle(0.66f, 0.60f, 0.035f, p)
    p.color = INK; p.style = Paint.Style.STROKE; p.strokeWidth = 0.025f
    when {
        f < 0.25f -> c.drawArc(RectF(0.44f, 0.60f, 0.56f, 0.68f), 200f, 140f, false, p)
        f >= 1f -> { // small open smile with a pink tongue (the big black one looked odd)
            p.style = Paint.Style.FILL; c.drawArc(RectF(0.445f, 0.565f, 0.555f, 0.665f), 0f, 180f, true, p)
            p.color = 0xFFF28FA0.toInt(); c.drawArc(RectF(0.47f, 0.60f, 0.53f, 0.66f), 0f, 180f, true, p)
        }
        else -> c.drawArc(RectF(0.43f, 0.55f, 0.57f, 0.65f), 20f, 140f, false, p)
    }
    p.style = Paint.Style.FILL
    }

    if (plus) { // "+" badge for the widget button
        p.color = 0xFFFFFFFF.toInt(); c.drawCircle(0.84f, 0.16f, 0.15f, p)
        p.color = 0xFF3A8FE0.toInt(); p.style = Paint.Style.STROKE; p.strokeWidth = 0.05f; p.strokeCap = Paint.Cap.ROUND
        c.drawLine(0.77f, 0.16f, 0.91f, 0.16f, p); c.drawLine(0.84f, 0.09f, 0.84f, 0.23f, p)
    }
    c.restore()
}

fun glassBitmap(px: Int, fill: Float, face: Boolean = true): Bitmap =
    Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { drawGlass(Canvas(it), px.toFloat(), fill, 0.25f, plus = true, face = face) }

/** Glass that rises smoothly to [fill] and keeps its water waving. */
@Composable
fun GlassView(fill: Float, modifier: Modifier) {
    val shown by animateFloatAsState(fill.coerceIn(0f, 1f), tween(900), label = "glass")
    val wave by rememberInfiniteTransition(label = "wave").animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart), label = "t")
    val t = if (LocalSerious.current) 0f else wave // serious mode: still water
    val face = !LocalSerious.current
    ComposeCanvas(modifier) { drawIntoCanvas { drawGlass(it.nativeCanvas, size.minDimension, shown, t, face = face) } }
}
