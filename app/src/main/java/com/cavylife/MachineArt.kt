package com.cavylife

import android.graphics.Canvas
import android.graphics.Paint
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

// Drawn pictures for exercises with no open photo: the machine or gear, with the cavy doing the move.
// Everything is in 0..1 units; t 0..1 is one repetition.

private const val FRAME = 0xFF5B636E.toInt()
private const val FRAME_HI = 0xFF8B95A1.toInt()
private const val PAD = 0xFF3F3A36.toInt()
private const val PAD_HI = 0xFF5E5650.toInt()
private const val PLATE = 0xFF2F3338.toInt()
private const val CABLE = 0xFF222222.toInt()
private const val FLOOR = 0x22000000
private const val SAND = 0xFFB99B6B.toInt()
private const val SLIDE = 0xFF4DA8E8.toInt()
private const val PAW = 0xFFF2A0B0.toInt()

/** Exercise ids that have their own drawing. */
val MACHINE_ART = setOf(
    "cl_hip_thrust_machine", "cl_glute_kickback_machine", "cl_torso_rotation", "cl_belt_squat", "cl_pullover_machine", "cl_rear_delt_machine",
    "cl_cable_kickback", "cl_cable_squat", "cl_cable_pullthrough_rdl", "cl_cable_hip_abduction", "cl_sandbag_carry",
    "cl_slider_hamstring_curl", "cl_slider_mountain_climber", "cl_ghd_situp", "Kettlebell_Halo", "Kettlebell_Halo_With_Overhead_Extension",
)

private class Art(val c: Canvas, val look: CavyLook, val t: Float, val plain: Boolean) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val u = (1 - cos(2 * PI.toFloat() * t)) / 2 // 0 → 1 → 0 over a rep
    val s = sin(2 * PI.toFloat() * t)

    fun floor() { p.style = Paint.Style.FILL; p.color = FLOOR; c.drawRect(0f, 0.93f, 1f, 0.95f, p) }

    fun tube(x1: Float, y1: Float, x2: Float, y2: Float, w: Float = 0.03f) {
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = w; p.color = FRAME; c.drawLine(x1, y1, x2, y2, p)
        p.strokeWidth = w * 0.35f; p.color = FRAME_HI; c.drawLine(x1, y1 - w * 0.15f, x2, y2 - w * 0.15f, p)
        p.style = Paint.Style.FILL
    }

    fun pad(l: Float, t: Float, r: Float, b: Float) {
        p.style = Paint.Style.FILL
        val rad = minOf(r - l, b - t) * 0.45f
        p.color = PAD; c.drawRoundRect(RectF(l, t, r, b), rad, rad, p)
        p.color = PAD_HI; c.drawRoundRect(RectF(l + (r - l) * 0.08f, t + (b - t) * 0.1f, r - (r - l) * 0.08f, t + (b - t) * 0.35f), rad * 0.6f, rad * 0.6f, p)
    }

    fun roller(x: Float, y: Float, r: Float) { p.style = Paint.Style.FILL; p.color = PAD; c.drawCircle(x, y, r, p); p.color = PAD_HI; c.drawCircle(x - r * 0.3f, y - r * 0.3f, r * 0.35f, p) }

    /** A weight-stack tower at [x]: frame, guide rods and plates; the top [moving] plates rise by [lift]. */
    fun stack(x: Float, top: Float, lift: Float, moving: Int = 3) {
        tube(x - 0.07f, top, x - 0.07f, 0.93f, 0.025f); tube(x + 0.07f, top, x + 0.07f, 0.93f, 0.025f); tube(x - 0.07f, top, x + 0.07f, top, 0.025f)
        p.style = Paint.Style.FILL
        for (i in 0 until 8) {
            val up = if (i >= 8 - moving) lift else 0f
            val y = 0.90f - (i + 1) * 0.035f - up
            p.color = PLATE; c.drawRoundRect(RectF(x - 0.055f, y, x + 0.055f, y + 0.031f), 0.006f, 0.006f, p)
            p.color = 0x33FFFFFF; c.drawRect(x - 0.05f, y + 0.004f, x + 0.05f, y + 0.009f, p)
        }
    }

    fun pulley(x: Float, y: Float) { p.style = Paint.Style.FILL; p.color = FRAME_HI; c.drawCircle(x, y, 0.028f, p); p.color = FRAME; c.drawCircle(x, y, 0.012f, p) }

    fun cable(x1: Float, y1: Float, x2: Float, y2: Float) {
        p.style = Paint.Style.STROKE; p.strokeWidth = 0.007f; p.color = CABLE; c.drawLine(x1, y1, x2, y2, p); p.style = Paint.Style.FILL
    }

    fun handle(x: Float, y: Float) { p.style = Paint.Style.FILL; p.color = PLATE; c.drawRoundRect(RectF(x - 0.035f, y - 0.014f, x + 0.035f, y + 0.014f), 0.012f, 0.012f, p) }

    fun paw(x: Float, y: Float, r: Float = 0.028f) { p.style = Paint.Style.FILL; p.color = PAW; c.drawCircle(x, y, r, p) }

    /** The cavy, its feet centred on ([x], [y]), [size] wide, turned [deg] around its feet. */
    fun cavy(x: Float, y: Float, size: Float, deg: Float = 0f, sx: Float = 1f, sy: Float = 1f) {
        if (plain) return
        c.save()
        c.translate(x, y); c.rotate(deg); c.scale(size * sx, size * sy); c.translate(-0.5f, -0.92f)
        drawCavy(c, 1f, look.copy(scene = false), t)
        c.restore()
    }

    fun kettlebell(x: Float, y: Float, r: Float) {
        p.color = PLATE; p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.28f
        c.drawArc(RectF(x - r * 0.55f, y - r * 1.55f, x + r * 0.55f, y - r * 0.4f), 180f, 180f, false, p)
        p.style = Paint.Style.FILL; c.drawCircle(x, y, r, p)
        p.color = 0x55FFFFFF; c.drawCircle(x - r * 0.35f, y - r * 0.35f, r * 0.25f, p)
    }

    fun slider(x: Float, y: Float) { p.style = Paint.Style.FILL; p.color = SLIDE; c.drawOval(RectF(x - 0.06f, y - 0.018f, x + 0.06f, y + 0.018f), p); p.color = 0x55FFFFFF; c.drawOval(RectF(x - 0.04f, y - 0.014f, x + 0.02f, y - 0.002f), p) }

    fun mat() { p.style = Paint.Style.FILL; p.color = 0xFF7CC8B0.toInt(); c.drawRoundRect(RectF(0.02f, 0.90f, 0.98f, 0.95f), 0.02f, 0.02f, p) }
}

/** Draws the picture for exercise [id] (one of [MACHINE_ART]). */
fun drawMachineArt(c: Canvas, size: Float, look: CavyLook, id: String, t: Float, plain: Boolean = false) { // plain: the machine alone (serious mode)
    c.save(); c.scale(size, size)
    with(Art(c, look, t, plain)) {
        when (id) {
            "cl_hip_thrust_machine" -> {
                floor()
                // Back pad on the left, a padded belt over the hips pushed up as the hips rise.
                tube(0.12f, 0.93f, 0.12f, 0.62f); tube(0.30f, 0.93f, 0.30f, 0.62f); pad(0.06f, 0.55f, 0.36f, 0.64f)
                tube(0.95f, 0.93f, 0.95f, 0.55f)
                val hip = 0.70f - 0.14f * u
                cavy(0.52f, 0.93f - 0.10f * u, 0.62f, -12f * u)
                tube(0.95f, 0.60f, 0.58f, hip - 0.02f, 0.025f); roller(0.56f, hip, 0.05f)
                p.color = PLATE; c.drawCircle(0.86f, 0.60f - 0.03f * u, 0.07f, p)
                paw(0.36f, 0.91f); paw(0.70f, 0.91f)
            }
            "cl_glute_kickback_machine" -> {
                floor(); stack(0.86f, 0.18f, 0.12f * u)
                // Chest pad and handles in front, the foot plate behind swings back and up.
                tube(0.60f, 0.93f, 0.60f, 0.42f); pad(0.50f, 0.36f, 0.70f, 0.46f); tube(0.62f, 0.32f, 0.72f, 0.32f, 0.02f)
                cavy(0.48f, 0.93f, 0.6f, 4f * u)
                val a = Math.toRadians((200.0 - 60.0 * u)).toFloat()
                val fx = 0.26f + 0.24f * cos(a); val fy = 0.78f + 0.24f * sin(a)
                tube(0.26f, 0.78f, fx, fy, 0.022f); pad(fx - 0.05f, fy - 0.02f, fx + 0.05f, fy + 0.02f); paw(fx + 0.02f, fy - 0.03f)
                cable(0.86f, 0.15f, 0.26f, 0.78f); pulley(0.86f, 0.15f)
            }
            "cl_torso_rotation" -> {
                floor()
                tube(0.5f, 0.93f, 0.5f, 0.74f, 0.04f); pad(0.30f, 0.70f, 0.70f, 0.78f) // seat
                tube(0.5f, 0.30f, 0.5f, 0.10f, 0.03f); pad(0.40f, 0.05f, 0.60f, 0.12f) // top disc / stack cover
                // The cavy and its chest pads turn side to side.
                val tw = 0.35f * s
                cavy(0.5f, 0.72f, 0.58f, 0f, 1f - 0.2f * abs(s))
                c.save(); c.rotate(14f * s, 0.5f, 0.42f)
                tube(0.22f, 0.42f, 0.78f, 0.42f, 0.025f); pad(0.18f, 0.36f, 0.27f, 0.50f); pad(0.73f, 0.36f, 0.82f, 0.50f)
                c.restore()
                paw(0.5f + 0.2f * (1 + tw) * 0.5f, 0.44f); paw(0.5f - 0.2f * (1 - tw) * 0.5f, 0.44f)
            }
            "cl_belt_squat" -> {
                floor()
                // Two raised platforms, a belt round the hips with a chain to the lever under them.
                pad(0.08f, 0.80f, 0.40f, 0.86f); pad(0.60f, 0.80f, 0.92f, 0.86f)
                tube(0.06f, 0.92f, 0.94f, 0.92f, 0.02f)
                val drop = 0.13f * u
                cavy(0.5f, 0.82f, 0.62f, 0f, 1f + 0.08f * u, 1f - 0.2f * u)
                val beltY = 0.62f + drop * 0.6f
                p.color = 0xFF8C5A3C.toInt(); c.drawRoundRect(RectF(0.26f, beltY - 0.02f, 0.74f, beltY + 0.02f), 0.02f, 0.02f, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = 0.01f; p.color = FRAME_HI
                for (i in 0 until 5) c.drawOval(RectF(0.49f, beltY + 0.03f + i * 0.04f, 0.51f, beltY + 0.06f + i * 0.04f), p)
                p.style = Paint.Style.FILL; p.color = PLATE; c.drawCircle(0.5f, 0.90f, 0.05f, p)
            }
            "cl_pullover_machine" -> {
                floor(); stack(0.88f, 0.15f, 0.1f * u)
                tube(0.42f, 0.93f, 0.42f, 0.74f, 0.04f); pad(0.24f, 0.70f, 0.64f, 0.78f); tube(0.20f, 0.74f, 0.20f, 0.30f); pad(0.14f, 0.30f, 0.26f, 0.72f)
                cavy(0.44f, 0.72f, 0.56f)
                // The bar sweeps from behind the head down to the belly.
                val a = Math.toRadians(-150.0 + 120.0 * u).toFloat()
                val bx = 0.44f + 0.30f * cos(a); val by = 0.40f + 0.30f * sin(a)
                tube(0.44f, 0.40f, bx, by, 0.022f); tube(bx - 0.08f, by, bx + 0.08f, by, 0.028f); paw(bx - 0.05f, by); paw(bx + 0.05f, by)
                cable(0.88f, 0.12f, 0.44f, 0.40f); pulley(0.88f, 0.12f)
            }
            "cl_rear_delt_machine" -> {
                floor(); stack(0.5f, 0.06f, 0.08f * u, 2)
                tube(0.5f, 0.93f, 0.5f, 0.78f, 0.04f); pad(0.30f, 0.76f, 0.70f, 0.83f)
                cavy(0.5f, 0.80f, 0.56f)
                // Arms swing out and back from the shoulders.
                val reach = 0.10f + 0.24f * u
                for (side in listOf(-1f, 1f)) {
                    val hx = 0.5f + side * reach; tube(0.5f + side * 0.08f, 0.22f, hx, 0.42f, 0.022f)
                    tube(hx, 0.38f, hx, 0.48f, 0.026f); paw(hx, 0.44f)
                }
                pad(0.44f, 0.26f, 0.56f, 0.54f) // chest pad in front
            }
            "cl_cable_kickback" -> {
                floor(); tube(0.90f, 0.06f, 0.90f, 0.93f, 0.05f); pulley(0.88f, 0.80f)
                cavy(0.42f, 0.93f, 0.62f, 18f)
                // One paw pushes the cable back and up behind the body.
                val hx = 0.20f - 0.08f * u; val hy = 0.62f - 0.12f * u
                cable(0.88f, 0.80f, hx, hy); handle(hx, hy); paw(hx, hy)
            }
            "cl_cable_squat" -> {
                floor(); tube(0.90f, 0.06f, 0.90f, 0.93f, 0.05f); pulley(0.88f, 0.88f)
                val drop = 0.14f * u
                cavy(0.45f, 0.93f, 0.64f, 0f, 1f + 0.08f * u, 1f - 0.2f * u)
                val hy = 0.55f + drop
                cable(0.88f, 0.88f, 0.45f, hy); handle(0.45f, hy); paw(0.40f, hy); paw(0.50f, hy)
            }
            "cl_cable_pullthrough_rdl" -> {
                floor(); tube(0.08f, 0.06f, 0.08f, 0.93f, 0.05f); pulley(0.10f, 0.88f)
                // Hinge at the hips with the rope running back between the legs.
                cavy(0.55f, 0.93f, 0.62f, -28f * (1 - u))
                val hx = 0.42f + 0.12f * u; val hy = 0.80f - 0.08f * u
                cable(0.10f, 0.88f, hx, hy); handle(hx, hy); paw(hx, hy)
            }
            "cl_cable_hip_abduction" -> {
                floor(); tube(0.08f, 0.06f, 0.08f, 0.93f, 0.05f); pulley(0.10f, 0.88f)
                cavy(0.52f, 0.93f, 0.62f, -6f * u)
                // An ankle strap on the outer foot; the leg lifts out to the side.
                val fx = 0.70f + 0.12f * u; val fy = 0.90f - 0.10f * u
                cable(0.10f, 0.88f, fx, fy); p.color = 0xFF3A6EA5.toInt(); c.drawRoundRect(RectF(fx - 0.035f, fy - 0.018f, fx + 0.035f, fy + 0.018f), 0.01f, 0.01f, p); paw(fx, fy - 0.03f, 0.03f)
                paw(0.20f, 0.42f) // holding the tower
            }
            "cl_sandbag_carry" -> {
                floor()
                val b = 0.02f * abs(s)
                cavy(0.5f, 0.93f - b, 0.66f, 3f * s)
                // Hugged low against the belly, under the face.
                p.color = SAND; c.drawRoundRect(RectF(0.27f, 0.78f - b, 0.73f, 0.92f - b), 0.06f, 0.06f, p)
                p.color = 0x33000000; c.drawRect(0.27f, 0.84f - b, 0.73f, 0.86f - b, p)
                paw(0.29f, 0.82f - b); paw(0.71f, 0.82f - b)
            }
            "cl_slider_hamstring_curl" -> {
                mat()
                // On the back, heels on sliders: the feet slide out and back in under a bridge.
                cavy(0.42f, 0.90f, 0.5f, -70f + 10f * u)
                val fx = 0.62f + 0.22f * (1 - u)
                slider(fx, 0.89f); paw(fx, 0.86f)
                p.color = FRAME_HI; p.alpha = 120
                p.style = Paint.Style.STROKE; p.strokeWidth = 0.012f; c.drawLine(fx + 0.08f, 0.86f, fx + 0.14f, 0.86f, p); p.style = Paint.Style.FILL; p.alpha = 255
            }
            "cl_slider_mountain_climber" -> {
                mat()
                cavy(0.42f, 0.88f, 0.52f, 22f)
                paw(0.68f, 0.88f); paw(0.62f, 0.88f) // hands on the floor
                val a = 0.12f * s
                slider(0.22f + a, 0.89f); slider(0.22f - a, 0.89f)
                paw(0.22f + a, 0.86f); paw(0.22f - a, 0.86f)
            }
            "cl_ghd_situp" -> {
                floor()
                // The GHD: a pad on a frame with foot rollers; the cavy leans back over the pad and sits up.
                tube(0.20f, 0.93f, 0.30f, 0.62f); tube(0.62f, 0.93f, 0.56f, 0.62f); tube(0.10f, 0.92f, 0.90f, 0.92f, 0.025f)
                pad(0.26f, 0.56f, 0.62f, 0.66f)
                tube(0.70f, 0.62f, 0.86f, 0.50f, 0.022f); roller(0.86f, 0.46f, 0.035f); roller(0.86f, 0.56f, 0.035f)
                cavy(0.44f, 0.60f, 0.52f, -75f * (1 - u))
                paw(0.84f, 0.51f)
            }
            else -> { // kettlebell halo (with an overhead press for the second one)
                floor()
                cavy(0.5f, 0.93f, 0.66f)
                val a = 2 * PI.toFloat() * t
                val up = if (id == "Kettlebell_Halo_With_Overhead_Extension") 0.10f * maxOf(0f, sin(a)) else 0f
                val kx = 0.5f + 0.30f * cos(a); val ky = 0.20f + 0.05f * sin(a) - up
                kettlebell(kx, ky, 0.065f); paw(kx - 0.03f, ky - 0.08f); paw(kx + 0.03f, ky - 0.08f)
            }
        }
    }
    c.restore()
}

/** An exercise with no photo: its drawn picture when there is one, else the cavy doing its kind of move. */
@Composable
fun ExCavyView(look: CavyLook, e: Ex, modifier: Modifier) {
    if (e.id !in MACHINE_ART) { CavyMoveView(look, drawMoveFor(e), modifier); return }
    val t by rememberInfiniteTransition(label = "art").animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart), label = "t")
    val plain = LocalSerious.current
    ComposeCanvas(modifier.aspectRatio(1f)) { drawIntoCanvas { drawMachineArt(it.nativeCanvas, size.minDimension, look, e.id, t, plain) } }
}
