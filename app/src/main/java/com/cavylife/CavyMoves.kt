package com.cavylife

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val IRON = 0xFF4A4F57.toInt()
private const val STEEL = 0xFF9AA3AD.toInt()

/**
 * The cavy doing [move] in a loop ([t] 0..1 is one repetition). Drawn in 0..1 units around [drawCavy],
 * with a few props. [fast] doubles wheel/bike speed (running).
 */
fun drawCavyMove(c: Canvas, size: Float, look: CavyLook, move: Move, t: Float, fast: Boolean = false) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val ph = 2 * PI.toFloat() * t
    val u = (1 - cos(ph)) / 2 // 0 → 1 → 0
    val s = sin(ph)
    val k = if (fast) 2 else 1
    c.save(); c.scale(size, size)
    fun cavy(block: () -> Unit = {}) { c.save(); block(); drawCavy(c, 1f, look, t); c.restore() }
    when (move) {
        Move.SQUAT -> {
            val sy = 1 - 0.16f * u
            cavy { c.scale(1 + 0.08f * u, sy, 0.5f, 0.87f) }
            barbell(c, p, 0.87f - (0.87f - 0.30f) * sy)
        }
        Move.PUSH -> {
            cavy { c.translate(0f, 0.015f * u) }
            val y = 0.62f - 0.42f * u
            dumbbell(c, p, 0.10f, y); dumbbell(c, p, 0.90f, y)
        }
        Move.PULL -> {
            p.color = STEEL; p.strokeWidth = 0.035f; p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
            c.drawLine(0.05f, 0.10f, 0.95f, 0.10f, p); p.style = Paint.Style.FILL
            val dy = 0.14f * (1 - u) - 0.02f
            cavy { c.translate(0f, dy); c.scale(0.9f, 0.9f, 0.5f, 0.5f) }
            p.color = 0xFFF2A0B0.toInt() // paws on the bar
            c.drawCircle(0.36f, 0.11f, 0.03f, p); c.drawCircle(0.64f, 0.11f, 0.03f, p)
        }
        Move.HINGE -> {
            c.save(); c.rotate(-18f * u, 0.5f, 0.87f)
            drawCavy(c, 1f, look, t)
            kettlebell(c, p, 0.5f, 0.80f + 0.03f * u, 0.09f)
            c.restore()
        }
        Move.LUNGE -> cavy { c.translate(0.07f * s, 0.03f * abs(s)); c.scale(1f, 1 - 0.07f * abs(s), 0.5f, 0.87f) }
        Move.CORE -> {
            mat(c, p)
            cavy { c.rotate(-35f * (1 - u), 0.5f, 0.87f) }
        }
        Move.JUMP -> {
            val j = sin(PI.toFloat() * t)
            cavy { c.translate(0f, -0.14f * j); c.scale(1f, 1 - 0.06f * (1 - j), 0.5f, 0.87f) }
            p.color = 0xFF8C5A3C.toInt(); p.style = Paint.Style.STROKE; p.strokeWidth = 0.014f; p.strokeCap = Paint.Cap.ROUND
            c.drawPath(Path().apply { moveTo(0.10f, 0.60f - 0.14f * j); quadTo(0.5f, 0.60f - 0.5f * cos(ph) * 1.0f, 0.90f, 0.60f - 0.14f * j) }, p)
            p.style = Paint.Style.FILL
        }
        Move.STRETCH -> {
            mat(c, p)
            cavy { c.rotate(14f * s, 0.5f, 0.87f) }
        }
        Move.CARRY -> {
            val b = 0.025f * abs(s)
            cavy { c.translate(0f, -b) }
            kettlebell(c, p, 0.10f, 0.72f - b, 0.08f); kettlebell(c, p, 0.90f, 0.72f - b, 0.08f)
        }
        Move.WHEEL -> {
            wheel(c, p, 0.5f, 0.52f, 0.47f, 360f * t * k)
            cavy { c.translate(0f, -0.02f * abs(sin(ph * 2 * k))); c.scale(0.78f, 0.78f, 0.5f, 0.92f) }
        }
        Move.BIKE -> {
            val a = 360f * t * k * 2
            wheel(c, p, 0.24f, 0.86f, 0.12f, a); wheel(c, p, 0.76f, 0.86f, 0.12f, a)
            p.color = 0xFFE8505B.toInt(); p.style = Paint.Style.STROKE; p.strokeWidth = 0.025f; p.strokeCap = Paint.Cap.ROUND
            c.drawLine(0.24f, 0.86f, 0.5f, 0.72f, p); c.drawLine(0.5f, 0.72f, 0.76f, 0.86f, p); c.drawLine(0.70f, 0.66f, 0.76f, 0.86f, p)
            p.style = Paint.Style.FILL
            cavy { c.translate(0f, -0.15f + 0.01f * abs(sin(ph * 2 * k))); c.scale(0.8f, 0.8f, 0.5f, 0.87f) }
        }
        Move.MACHINE -> {
            // A weight-stack machine behind; the plates lift with each rep.
            p.color = IRON; c.drawRoundRect(RectF(0.80f, 0.08f, 0.86f, 0.92f), 0.01f, 0.01f, p); c.drawRect(RectF(0.66f, 0.08f, 0.86f, 0.12f), p)
            p.color = STEEL; c.drawRect(RectF(0.88f, 0.10f, 0.97f, 0.92f), p)
            p.color = IRON
            val lift = 0.18f * u
            // 6 plates from the bottom; the top 2 are the ones picked and they rise.
            for (i in 0 until 6) { val up = if (i >= 4) lift else 0f; c.drawRoundRect(RectF(0.885f, 0.88f - (i + 1) * 0.05f - up, 0.965f, 0.92f - (i + 1) * 0.05f - up), 0.008f, 0.008f, p) }
            p.color = 0xFF8C5A3C.toInt(); c.drawRoundRect(RectF(0.06f, 0.84f, 0.74f, 0.90f), 0.02f, 0.02f, p) // seat
            cavy { c.translate(-0.06f, -0.04f - 0.02f * u); c.scale(0.86f, 0.86f, 0.5f, 0.9f) }
            p.color = STEEL; p.style = Paint.Style.STROKE; p.strokeWidth = 0.025f; p.strokeCap = Paint.Cap.ROUND
            c.drawLine(0.66f, 0.10f, 0.66f, 0.40f - 0.12f * u, p); p.style = Paint.Style.FILL
            p.color = IRON; c.drawRoundRect(RectF(0.60f, 0.40f - 0.12f * u, 0.72f, 0.44f - 0.12f * u), 0.02f, 0.02f, p) // handle
        }
        Move.CABLE -> {
            // A cable tower on the right; the cable runs to a handle in the cavy's paw.
            p.color = IRON; c.drawRoundRect(RectF(0.88f, 0.04f, 0.95f, 0.94f), 0.01f, 0.01f, p)
            p.color = STEEL; c.drawCircle(0.885f, 0.12f, 0.035f, p)
            cavy { c.translate(-0.08f, 0f); c.scale(0.86f, 0.86f, 0.5f, 0.9f); c.rotate(-4f * u, 0.5f, 0.9f) }
            val hx = 0.62f - 0.22f * u; val hy = 0.60f - 0.16f * u
            p.color = 0xFF333333.toInt(); p.style = Paint.Style.STROKE; p.strokeWidth = 0.008f
            c.drawLine(0.885f, 0.12f, hx, hy, p); p.style = Paint.Style.FILL
            p.color = IRON; c.drawCircle(hx, hy, 0.03f, p)
        }
        Move.OVERHEAD -> {
            // A kettlebell circling the head (halo) or lifted above it.
            cavy { c.translate(0f, 0.01f * u) }
            val a = ph
            kettlebell(c, p, 0.5f + 0.30f * cos(a), 0.16f + 0.06f * sin(a), 0.07f)
        }
        Move.SWIM -> {
            cavy { c.translate(0f, 0.08f + 0.025f * s); c.rotate(6f * s, 0.5f, 0.6f) }
            p.color = 0xCC4DA8E8.toInt()
            c.drawPath(Path().apply {
                moveTo(0f, 1f); lineTo(0f, 0.72f)
                var x = 0f
                while (x <= 1.001f) { lineTo(x, 0.72f + 0.025f * sin(ph + x * 12f)); x += 0.05f }
                lineTo(1f, 1f); close()
            }, p)
        }
    }
    c.restore()
}

private fun barbell(c: Canvas, p: Paint, y: Float) {
    p.color = STEEL; c.drawRect(0.02f, y - 0.012f, 0.98f, y + 0.012f, p)
    p.color = IRON
    for (x in listOf(0.04f, 0.88f)) c.drawRoundRect(RectF(x, y - 0.08f, x + 0.08f, y + 0.08f), 0.02f, 0.02f, p)
}

private fun dumbbell(c: Canvas, p: Paint, x: Float, y: Float) {
    p.color = STEEL; c.drawRect(x - 0.01f, y - 0.06f, x + 0.01f, y + 0.06f, p)
    p.color = IRON
    c.drawRoundRect(RectF(x - 0.045f, y - 0.09f, x + 0.045f, y - 0.05f), 0.015f, 0.015f, p)
    c.drawRoundRect(RectF(x - 0.045f, y + 0.05f, x + 0.045f, y + 0.09f), 0.015f, 0.015f, p)
}

private fun kettlebell(c: Canvas, p: Paint, x: Float, y: Float, r: Float) {
    p.color = IRON; p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.25f
    c.drawArc(RectF(x - r * 0.55f, y - r * 1.5f, x + r * 0.55f, y - r * 0.4f), 180f, 180f, false, p)
    p.style = Paint.Style.FILL; c.drawCircle(x, y, r, p)
    p.color = 0x55FFFFFF; c.drawCircle(x - r * 0.35f, y - r * 0.35f, r * 0.25f, p)
}

private fun mat(c: Canvas, p: Paint) {
    p.color = 0xFF7CC8B0.toInt(); c.drawRoundRect(RectF(0.02f, 0.88f, 0.98f, 0.95f), 0.03f, 0.03f, p)
}

private fun wheel(c: Canvas, p: Paint, x: Float, y: Float, r: Float, deg: Float) {
    p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
    p.color = STEEL; p.strokeWidth = r * 0.08f; c.drawCircle(x, y, r, p)
    p.strokeWidth = r * 0.03f
    c.save(); c.rotate(deg, x, y)
    for (i in 0 until 6) { c.rotate(30f, x, y); c.drawLine(x - r, y, x + r, y, p) }
    c.restore()
    p.style = Paint.Style.FILL
}

/** The cavy looping [move]; one repetition takes [periodMs]. */
@Composable
fun CavyMoveView(look: CavyLook, move: Move, modifier: Modifier, fast: Boolean = false, periodMs: Int = 1600) {
    if (LocalSerious.current) return
    val t by rememberInfiniteTransition(label = "move").animateFloat(0f, 1f, infiniteRepeatable(tween(periodMs, easing = LinearEasing), RepeatMode.Restart), label = "t")
    ComposeCanvas(modifier.aspectRatio(1f)) { drawIntoCanvas { drawCavyMove(it.nativeCanvas, size.minDimension, look, move, t, fast) } }
}
