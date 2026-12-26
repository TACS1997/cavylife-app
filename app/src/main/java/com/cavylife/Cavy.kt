package com.cavylife

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.sin

private class Coat(val base: Int, val blaze: Int, val ear: Int, val patchA: Int?, val patchB: Int?, val earR: Int = ear)

private fun coat(f: Fur) = when (f) {
    Fur.GINGER -> Coat(0xFFE8893A.toInt(), 0xFFFFF3E0.toInt(), 0xFFC8692A.toInt(), null, null)
    Fur.WHITE -> Coat(0xFFFAF3E8.toInt(), 0xFFFFFFFF.toInt(), 0xFFEBC9B5.toInt(), null, null)
    Fur.BLACK_WHITE -> Coat(0xFFFAF3E8.toInt(), 0xFFFFFFFF.toInt(), 0xFF3A3330.toInt(), 0xFF3A3330.toInt(), 0xFF3A3330.toInt())
    Fur.TRICOLOUR -> Coat(0xFFFAF3E8.toInt(), 0xFFFFFFFF.toInt(), 0xFF3A3330.toInt(), 0xFFE8893A.toInt(), 0xFF3A3330.toInt())
    // Domino: white front, black back half, one dark ear and one pink.
    Fur.NELITO -> Coat(0xFFFBF8F4.toInt(), 0xFFFFFFFF.toInt(), 0xFF4A3A30.toInt(), null, null, earR = 0xFFF0BDB4.toInt())
    // Toffee: long fluffy coat, white with orange/brown and black.
    Fur.OSCAR -> Coat(0xFFFBF6EE.toInt(), 0xFFFFFFFF.toInt(), OSCAR_EAR, 0xFFD9822B.toInt(), 0xFFD9822B.toInt())
}

/** The main colours for the pixel pet: fur, back patch, ears (the maker's own colours win). */
fun pixelCoat(fur: Fur, m: CavyMaker): Triple<Int, Int, Int> {
    val c = coat(fur)
    val base = m.base ?: c.base
    return Triple(base, m.patch ?: c.patchA ?: if (fur == Fur.NELITO) c.ear else base, m.earL ?: c.ear)
}

private val ATOP = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_ATOP)
private const val INK = 0xFF2B2118.toInt()
private const val PINK = 0xFFF2A0B0.toInt()
private const val NOSE = 0xFFE87A8C.toInt()

/**
 * Flat, cute front-facing guinea pig in a [size]×[size] box. [t] is the animation phase 0..1
 * (breathing, blinking, rumble). Shared by the app (Compose nativeCanvas) and the widgets (bitmap).
 */
fun drawCavy(c: Canvas, size: Float, look: CavyLook, t: Float, pose: Pose = Pose()) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    // Toffee is a long-haired cavy unless another breed is picked.
    // Toffee's ears used to be the same orange as his eye patches, so they vanished: older saves get his dark brown ears.
    val m = look.maker.let { mk -> if (look.fur == Fur.OSCAR) mk.copy(earL = mk.earL.takeUnless { it == OLD_OSCAR_EAR } ?: OSCAR_EAR, earR = mk.earR.takeUnless { it == OLD_OSCAR_EAR } ?: OSCAR_EAR) else mk }
    val breed = if (look.fur == Fur.OSCAR && m.breed == Breed.AMERICAN) Breed.PERUVIAN else m.breed
    // Own colours replace the coat (its patches then sit where a plain coat has them).
    val fur = if (m.base != null) Fur.GINGER else look.fur
    val k = (if (m.base != null) Coat(m.base, if (Color.luminance(m.base) > 0.8f) 0xFFFFFFFF.toInt() else 0xFFFFF8EE.toInt(), darker(m.base), m.patch, m.patch2) else coat(look.fur))
        .let { if (breed == Breed.SKINNY) skin(it) else it }
    fun skinned(l: List<Spot>) = if (breed != Breed.SKINNY) l else l.map { Spot(it.x, it.y, it.r, if (Color.luminance(it.col) < 0.1f) 0xFFB08578.toInt() else 0xFFC49A8C.toInt()) }
    val wave = sin(2 * PI * t).toFloat()
    c.save()
    // Draw in 0..1 units, inset a little so the thought bubble (which reaches past the top/right) is never cut.
    c.translate(size * 0.07f, size * 0.07f)
    c.scale(size * 0.86f, size * 0.86f)
    if (look.scene) look.outfit["BG"]?.let { drawBackground(c, p, it) }

    // Glow behind (long fast)
    if (look.mood == Mood.GLOWING) {
        p.shader = RadialGradient(0.5f, 0.55f, 0.5f, intArrayOf(0x88FFD36B.toInt(), 0x00FFD36B), null, Shader.TileMode.CLAMP)
        c.drawCircle(0.5f, 0.55f, 0.5f, p)
        p.shader = null
    }

    // Shadow. The 3D one breathes with the body and shrinks and fades while hopping.
    if ("shadow" in look.fx) {
        val r = 0.40f * (1f + 0.02f * wave) * (1f - 0.35f * pose.hop)
        val a = (0x66 * (1f - 0.5f * pose.hop)).toInt()
        p.shader = RadialGradient(0.5f, 0.91f, r, intArrayOf(a shl 24, (a / 3) shl 24, 0), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.save(); c.scale(1f, 0.18f, 0.5f, 0.91f); c.drawCircle(0.5f, 0.91f, r, p); c.restore()
    } else {
        p.shader = RadialGradient(0.5f, 0.905f, 0.34f, intArrayOf(0x40000000, 0x00000000), null, Shader.TileMode.CLAMP)
        c.save(); c.scale(1f, 0.16f, 0.5f, 0.905f); c.drawCircle(0.5f, 0.905f, 0.34f, p); c.restore()
    }
    p.shader = null
    c.translate(0f, -0.2f * pose.hop) // off the ground (the shadow stays)
    val yaw = pose.yaw

    // Body breathes a little; a rumbling tummy gives a quick little shake once per cycle (no marks drawn).
    val breathe = 1f + 0.015f * wave
    c.save()
    if (look.mood == Mood.RUMBLING && t > 0.82f) {
        val u = (t - 0.82f) / 0.18f
        c.rotate(3f * sin(u * 6 * PI).toFloat() * (1 - u), 0.5f, 0.9f)
    }
    c.scale(breathe, breathe, 0.5f, 0.9f)
    // Body shape 0..4 (2 = as drawn): slim is narrow and a bit taller, chubby much wider and lower, with a belly.
    val sh = (look.shape - 2).toFloat()

    val side = look.body
    val rSpots = skinned(rearSpots(fur, k)); val hSpots = skinned(headSpots(fur, k, side))
    if (side) { // the body behind and to the right; the head sits in front, a little to the left
        c.save(); c.scale(pose.facing, 1f, 0.5f, 0.5f) // turning around: squeezes through the middle, then faces the other way
        val rear = RectF(0.36f, 0.42f, 0.97f + 0.05f * sh, 0.95f)
        val back = RectF(0.20f, 0.34f, 0.88f + 0.03f * sh, 0.93f) // fills the gap between head and rump, so it is one round shape
        val shape = Path().apply { addOval(rear, Path.Direction.CW); op(Path().apply { addOval(back, Path.Direction.CW) }, Path.Op.UNION) }
        p.color = 0x33000000; c.save(); c.translate(0f, 0.006f); c.scale(1.012f, 1.012f, 0.6f, 0.65f); c.drawPath(shape, p); c.restore()
        val rearAt = { x: Float, y: Float -> colourAt(rSpots, k.base, x, y) }
        // Fluff and fur are painted into one layer, then patches and light go only over what is painted (SRC_ATOP),
        // so there is no edge between them. (A path union here failed on some frames and flashed a wrong shape.)
        c.saveLayer(-0.3f, -0.3f, 1.4f, 1.3f, null)
        coatHair(c, p, breed, rear, wave, rump = true, under = true, col = rearAt)
        p.color = k.base; c.drawPath(shape, p)
        p.xfermode = ATOP
        for (sp in rSpots) { p.color = sp.col; c.drawCircle(sp.x, sp.y, sp.r, p) }
        // Same light as the head: top-left highlight, darker round edge and underside.
        p.shader = RadialGradient(0.55f, 0.42f, 0.4f, intArrayOf(0x40FFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP); c.drawRect(-0.3f, -0.3f, 1.4f, 1.3f, p)
        p.shader = RadialGradient(0.62f, 0.6f, 0.46f, intArrayOf(0x00000000, 0x00000000, 0x48000000), floatArrayOf(0f, 0.65f, 1f), Shader.TileMode.CLAMP); c.drawRect(-0.3f, -0.3f, 1.4f, 1.3f, p)
        // A soft shadow where the head sits on the body, instead of a hard line.
        p.shader = RadialGradient(0.44f, 0.58f, 0.46f, intArrayOf(0x24000000, 0x00000000), floatArrayOf(0.6f, 1f), Shader.TileMode.CLAMP); c.drawRect(-0.3f, -0.3f, 1.4f, 1.3f, p)
        p.shader = null
        p.xfermode = null
        c.restore()
        coatHair(c, p, breed, rear, wave, rump = true, under = false, col = rearAt)
        p.color = PINK; c.drawOval(RectF(0.80f + 0.05f * sh, 0.90f, 0.93f + 0.05f * sh, 0.96f), p) // back foot, follows the body size
        c.restore() // turn: only the body swaps sides, the head keeps facing us (so ears and patches stay on their side)
        c.save(); c.translate(-0.07f * pose.facing + 0.025f * yaw, 0.02f); c.scale(0.94f, 0.94f, 0.5f, 0.55f) // head group: ears, head, face and its outfits
    }
    // Ears (droop outwards when thirsty). With long or fluffy hair they pop out of the fluff instead of hiding behind it.
    fun ears() {
        val droop = if (look.thirsty) 35f else 0f
        val earDown = if (look.thirsty) 0.06f else 0f
        c.save(); c.translate(-0.03f * yaw, earDown)
        val sz = 1.22f * (0.95f + 0.2f * m.earSize) // small, normal, big
        val shape = m.earShape // 0 round, 1 pointy, 2 long
        // [down] 0 up, 1 hanging down showing its back, 2 floppy: flips between front and back. [phase] offsets the two floppy ears.
        fun one(outer: Int, down: Int, phase: Float) {
            val flip = if (down == 2) sin(2 * PI * t + phase).toFloat() else if (down == 1) -1f else 1f
            val flop = when (down) { 1 -> 105f; 2 -> 70f + 10f * sin(2 * PI * t + phase).toFloat(); else -> 0f }
            c.save(); c.rotate(-20f - droop - flop, 0.28f, 0.30f); c.scale(sz, sz, 0.27f, 0.29f)
            // Turning over: squeezed across its width, the back shows when [flip] is below 0.
            c.scale(if (flip < 0) kotlin.math.min(flip, -0.25f) else kotlin.math.max(flip, 0.25f), 1f, 0.265f, 0f)
            fun draw(inset: Float) = when (shape) {
                1 -> c.drawPath(Path().apply { moveTo(0.18f + inset, 0.36f - inset * 0.5f); quadTo(0.17f + inset, 0.25f, 0.22f + inset * 0.4f, 0.13f + inset * 1.5f); quadTo(0.34f - inset, 0.22f, 0.36f - inset, 0.36f - inset * 0.5f); close() }, p)
                2 -> c.drawOval(RectF(0.18f + inset, 0.09f + inset * 1.2f, 0.35f - inset, 0.37f - inset * 0.6f), p)
                else -> c.drawOval(RectF(0.17f + inset, 0.20f + inset, 0.36f - inset, 0.36f - inset * 0.75f), p)
            }
            p.color = outer; draw(0f)
            if (flip >= 0) { p.color = 0xFFE58C9E.toInt(); draw(0.04f) } // the pink inside
            else { p.color = 0x2A000000; draw(0.035f) } // the back: a little darker, no pink
            c.restore()
        }
        val l = when (m.earPos) { 1 -> if (m.flopRight) 0 else 1; 2 -> 2; else -> 0 }
        val r = when (m.earPos) { 1 -> if (m.flopRight) 1 else 0; 2 -> 2; else -> 0 }
        one(m.earL ?: k.ear, l, 0f)
        c.save(); c.scale(-1f, 1f, 0.5f, 0f); one(m.earR ?: k.earR, r, 1.3f); c.restore() // the right ear is the left one mirrored
        c.restore()
    }
    if (!breed.hairy) ears()

    // Body: one round loaf (guinea pigs have no neck); with the little body this is the head.
    val body = if (side) RectF(0.14f, 0.20f, 0.86f, 0.86f) else RectF(0.10f - 0.075f * sh, 0.22f + 0.025f * sh, 0.90f + 0.075f * sh, 0.92f)
    val headAt = { x: Float, y: Float -> colourAt(hSpots, k.base, x, y) }
    p.color = if (side || breed.hairy) 0x00000000 else 0x33000000 // soft outline so white fur shows on light backgrounds
    c.drawOval(RectF(body.left - 0.008f, body.top - 0.008f, body.right + 0.008f, body.bottom + 0.008f), p)
    // Fluff and fur in one layer; patches, blaze and light only go over what is painted, so they cover the fluff too.
    c.saveLayer(-0.3f, -0.3f, 1.3f, 1.3f, null)
    coatHair(c, p, breed, body, wave, rump = false, under = true, col = headAt)
    p.color = k.base
    c.drawOval(body, p)
    p.xfermode = ATOP
    for (sp in hSpots) { p.color = sp.col; c.drawCircle(sp.x, sp.y, sp.r, p) }
    // Blaze + muzzle (slides with a head turn)
    p.color = k.blaze
    c.save(); c.translate(0.06f * yaw, 0f)
    c.drawPath(Path().apply {
        moveTo(0.5f, 0.24f)
        cubicTo(0.56f, 0.40f, 0.68f, 0.56f, 0.68f, 0.68f)
        cubicTo(0.68f, 0.80f, 0.58f, 0.84f, 0.5f, 0.84f)
        cubicTo(0.42f, 0.84f, 0.32f, 0.80f, 0.32f, 0.68f)
        cubicTo(0.32f, 0.56f, 0.44f, 0.40f, 0.5f, 0.24f)
        close()
    }, p)
    c.restore()
    // A little 3D: light from the top-left, a darker rounded edge. Soft shading makes both stronger, plus a shaded underside.
    val shade = "shade" in look.fx
    p.shader = RadialGradient(0.36f - 0.08f * yaw, 0.34f, 0.42f, intArrayOf(0x55FFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP)
    c.drawRect(-0.3f, -0.3f, 1.3f, 1.3f, p)
    // With the little body the dark edge fades out towards the body, so the head melts into it.
    p.shader = if (side) RadialGradient(0.62f, 0.5f, 0.6f, intArrayOf(0x00000000, 0x00000000, if (shade) 0x40000000 else 0x2A000000), floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP)
        else RadialGradient(0.5f, 0.52f, 0.5f, intArrayOf(0x00000000, 0x00000000, if (shade) 0x55000000 else 0x38000000), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
    c.drawRect(-0.3f, -0.3f, 1.3f, 1.3f, p)
    if (shade) {
        p.shader = android.graphics.LinearGradient(0f, 0.62f, 0f, 0.93f, 0x00000000, 0x30000000, Shader.TileMode.CLAMP)
        c.drawRect(-0.3f, -0.3f, 1.3f, 1.3f, p)
    }
    p.shader = null
    if ("shine" in look.fx && !side) { // rim light along the top-left edge
        p.style = Paint.Style.STROKE; p.strokeWidth = 0.014f; p.strokeCap = Paint.Cap.ROUND; p.color = 0x70FFFFFF
        c.drawArc(RectF(body.left + 0.02f, body.top + 0.02f, body.right - 0.02f, body.bottom - 0.02f), 195f, 70f, false, p)
        p.style = Paint.Style.FILL
    }
    coatHair(c, p, breed, body, wave, rump = false, under = false, col = headAt)
    if (look.headband) { // sweatband across the forehead
        p.color = 0xFFE8505B.toInt(); c.drawRect(0f, 0.335f, 1f, 0.395f, p)
        p.color = 0xCCFFFFFF.toInt(); c.drawRect(0f, 0.358f, 1f, 0.372f, p)
    }
    p.xfermode = null
    c.restore()
    if (breed.hairy) { c.save(); c.clipOutPath(Path().apply { addOval(body, Path.Direction.CW) }); ears(); c.restore() }
    if (look.headband) { // knot tails on the right
        p.color = 0xFFE8505B.toInt()
        c.drawPath(Path().apply { moveTo(0.86f, 0.36f); lineTo(0.99f, 0.30f + 0.01f * wave); lineTo(0.97f, 0.36f); close() }, p)
        c.drawPath(Path().apply { moveTo(0.86f, 0.37f); lineTo(0.98f, 0.44f - 0.01f * wave); lineTo(0.95f, 0.38f); close() }, p)
    }

    if (!look.headband) look.outfit["HAT"]?.let { drawHat(c, p, it, look.tints[it]) }

    // Belly: a soft lighter bump when chubby
    if (sh > 0 && !side) {
        p.color = k.blaze
        p.alpha = (70 * sh).toInt()
        c.drawOval(RectF(0.5f - 0.2f - 0.05f * sh, 0.70f, 0.5f + 0.2f + 0.05f * sh, 0.92f), p)
        p.alpha = 255
    }

    // The face turns with the head: features slide sideways and the far side gets narrower.
    c.save(); c.translate(0.07f * yaw, 0f); c.scale(1f - 0.12f * kotlin.math.abs(yaw), 1f, 0.5f, 0.6f)
    // Cheeks: puff out with food during the eating window, rounder when chubby; they bob while munching
    val chew = if (pose.munch >= 0f) 0.012f * sin(pose.munch * 8 * PI).toFloat() else 0f
    val puff = 0.075f + 0.06f * look.cheeks + 0.012f * sh + chew
    p.color = k.blaze
    c.drawCircle(0.36f, 0.66f, puff, p)
    c.drawCircle(0.64f, 0.66f, puff, p)
    if (shade) { // exactly the body's shading on top, so the cheeks are no brighter than the face around them
        for (g in listOf(android.graphics.LinearGradient(0f, 0.62f, 0f, 0.93f, 0x00000000, 0x30000000, Shader.TileMode.CLAMP),
                RadialGradient(0.5f, 0.52f, 0.5f, intArrayOf(0x00000000, 0x00000000, 0x55000000), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP))) {
            p.shader = g; c.drawCircle(0.36f, 0.66f, puff, p); c.drawCircle(0.64f, 0.66f, puff, p)
        }
        p.shader = null
    }
    p.color = if (look.puffed) 0xDDE8505B.toInt() else if (look.angry) 0xAAE8505B.toInt() else 0x55F2A0B0
    val blush = 0.035f + 0.02f * look.cheeks + (if (look.angry) 0.015f else 0f) + (if (look.puffed) 0.03f else 0f)
    c.drawCircle(0.31f, 0.63f, blush, p)
    c.drawCircle(0.69f, 0.63f, blush, p)

    // Eyes
    val blink = look.sleepy || t in 0.90f..0.95f // asleep: eyes closed
    val lookUp = if (look.mood == Mood.PEEKISH) -0.012f else 0f
    val shine = "shine" in look.fx
    val iris = when (m.eyes) { 1 -> 0xFF5A3A22.toInt(); 2 -> 0xFF9E2235.toInt(); else -> INK }
    eye(c, p, 0.37f, 0.50f, blink, lookUp, look.mood, shine, iris)
    eye(c, p, 0.63f, 0.50f, blink, lookUp, look.mood, shine, iris)

    // Brows: angry = steep V, determined = focused, hungry = worried (inner ends up)
    val feel = feeling(look)
    p.color = INK; p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
    when (feel) {
        Feeling.ANGRY -> { p.strokeWidth = 0.024f; c.drawLine(0.30f, 0.40f, 0.43f, 0.455f, p); c.drawLine(0.70f, 0.40f, 0.57f, 0.455f, p) }
        Feeling.STRONG -> { p.strokeWidth = 0.018f; c.drawLine(0.31f, 0.42f, 0.42f, 0.445f, p); c.drawLine(0.69f, 0.42f, 0.58f, 0.445f, p) }
        Feeling.HUNGRY, Feeling.THIRSTY -> { p.strokeWidth = 0.014f; c.drawLine(0.31f, 0.44f, 0.42f, 0.415f, p); c.drawLine(0.69f, 0.44f, 0.58f, 0.415f, p) }
        else -> {}
    }
    p.style = Paint.Style.FILL

    look.outfit["FACE"]?.let { drawFace(c, p, it, look.tints[it]) }

    // Nose, the "w" and two bunny teeth coming out from under it
    bunnyMouth(c, p, feel, wave, "shine" in look.fx, m.nose ?: NOSE, 0.8f + 0.25f * m.noseSize, t)
    c.restore() // face turn

    look.outfit["NECK"]?.let { drawNeck(c, p, it, look.tints[it]) }

    // Feet (front paws under the head with the little body; they shuffle a tiny bit)
    p.color = PINK
    val fx = 0.04f * sh // feet spread with the body
    val fy = if (side) -0.04f else 0f
    val step = if (side) 0.006f * wave else 0f
    c.drawOval(RectF(0.28f - fx + 0.03f, 0.87f + fy - step, 0.40f - fx + 0.02f, 0.93f + fy - step), p)
    c.drawOval(RectF(0.60f + fx - 0.02f, 0.87f + fy + step, 0.72f + fx - 0.03f, 0.93f + fy + step), p)
    p.color = 0x33000000.toInt()
    c.drawOval(RectF(0.29f - fx + 0.03f, 0.905f + fy - step, 0.39f - fx + 0.02f, 0.93f + fy - step), p)
    c.drawOval(RectF(0.61f + fx - 0.02f, 0.905f + fy + step, 0.71f + fx - 0.03f, 0.93f + fy + step), p)
    if (pose.munch >= 0f) food3d(c, p, pose, yaw)
    if (side) c.restore() // head group
    c.restore() // breathe
    if (!look.headband) look.outfit["TOY"]?.let { drawToy(c, p, it) }

    // Every feeling shows as a picture in a thought bubble above the head.
    thoughtBubble(c, p)
    // All pictures are sized to about 0.16 and centred on the bubble (each shape is drawn around a different anchor).
    val bx = 0.87f; val by = 0.075f
    when (feel) {
        Feeling.RELAXED -> heart(c, p, bx, by - 0.008f + 0.004f * wave, 0.12f)
        Feeling.PEEKISH -> carrot(c, p, bx, by, -50f + 6f * wave, 1.5f)
        Feeling.HUNGRY -> bowl(c, p, bx, by + 0.03f, 0.17f)
        Feeling.STRONG -> flame(c, p, bx, by + 0.045f + 0.004f * wave, 0.15f)
        Feeling.GLOWING -> { p.color = 0xFFFFC93C.toInt(); sparkle(c, p, bx, by, 0.08f * (1 + 0.1f * wave)) }
        Feeling.THIRSTY -> waterDrop(c, p, bx, by + 0.004f * wave, 0.17f)
        Feeling.EATING -> lettuce(c, p, bx, by, 8f * wave, 1.3f)
        Feeling.ANGRY -> anger(c, p, bx, by, 0.072f * (1 + 0.08f * wave))
        Feeling.TROPHY -> trophy(c, p, bx, by + 0.01f + 0.004f * wave, 0.15f)
        Feeling.SLEEPY -> zzz(c, p, bx, by + 0.004f * wave, 0.05f)
    }

    // Sparkles when glowing
    if (look.mood == Mood.GLOWING) {
        p.color = 0xFFFFC93C.toInt()
        sparkle(c, p, 0.15f, 0.25f, 0.035f * (1 + 0.3f * wave))
        sparkle(c, p, 0.86f, 0.55f, 0.03f * (1 - 0.3f * wave))
    }
    c.restore()
}

private fun eye(c: Canvas, p: Paint, x: Float, y: Float, blink: Boolean, dy: Float, mood: Mood, shine: Boolean, iris: Int) {
    p.color = if (blink) INK else iris
    if (blink) {
        p.style = Paint.Style.STROKE; p.strokeWidth = 0.014f; p.strokeCap = Paint.Cap.ROUND
        c.drawArc(RectF(x - 0.04f, y - 0.02f, x + 0.04f, y + 0.03f), 20f, 140f, false, p)
        p.style = Paint.Style.FILL
        return
    }
    c.drawCircle(x, y, 0.048f, p)
    p.color = Color.WHITE
    c.drawCircle(x + 0.015f, y - 0.018f + dy, 0.017f, p)
    c.drawCircle(x - 0.016f, y + 0.016f + dy, 0.008f, p)
    if (shine) { // a glossy eye: a soft light rim at the bottom
        p.style = Paint.Style.STROKE; p.strokeWidth = 0.006f; p.color = 0x55FFFFFF
        c.drawArc(RectF(x - 0.038f, y - 0.038f, x + 0.038f, y + 0.038f), 30f, 120f, false, p)
        p.style = Paint.Style.FILL
    }
    if (mood == Mood.GLOWING) { p.color = 0xFFFFC93C.toInt(); sparkle(c, p, x + 0.014f, y - 0.016f, 0.012f) }
}

/** "z z" of a sleeping cavy: a big Z and a small one. */
private fun zzz(c: Canvas, p: Paint, x: Float, y: Float, r: Float) {
    p.color = 0xFF5562CC.toInt(); p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
    for ((dx, dy, k) in listOf(Triple(-0.02f, 0.015f, 1f), Triple(0.035f, -0.03f, 0.6f))) {
        val s = r * k; p.strokeWidth = 0.012f * k
        c.drawPath(Path().apply { moveTo(x + dx - s, y + dy - s); lineTo(x + dx + s, y + dy - s); lineTo(x + dx - s, y + dy + s); lineTo(x + dx + s, y + dy + s) }, p)
    }
    p.style = Paint.Style.FILL
}

private fun thoughtBubble(c: Canvas, p: Paint) {
    p.color = 0xF2FFFFFF.toInt()
    c.drawCircle(0.74f, 0.27f, 0.022f, p); c.drawCircle(0.79f, 0.20f, 0.032f, p)
    c.drawOval(RectF(0.72f, -0.05f, 1.02f, 0.20f), p)
}

/** A carrot centred on (x, y), tilted by [deg]: tapered root with ridges and three leaves. */
private fun carrot(c: Canvas, p: Paint, x: Float, y: Float, deg: Float, scale: Float = 1f) {
    c.save(); c.translate(x, y); c.rotate(deg); c.scale(scale, scale)
    p.color = 0xFF6BA368.toInt() // leaves
    for (a in listOf(-28f, 0f, 28f)) { c.save(); c.rotate(a, 0f, -0.045f); c.drawOval(RectF(-0.011f, -0.095f, 0.011f, -0.045f), p); c.restore() }
    p.color = 0xFFF28C28.toInt() // root
    c.drawPath(Path().apply {
        moveTo(-0.026f, -0.045f); quadTo(0f, -0.058f, 0.026f, -0.045f)
        quadTo(0.022f, 0.01f, 0.004f, 0.068f); quadTo(0f, 0.074f, -0.004f, 0.068f)
        quadTo(-0.022f, 0.01f, -0.026f, -0.045f); close()
    }, p)
    p.color = 0xFFC8692A.toInt(); p.style = Paint.Style.STROKE; p.strokeWidth = 0.005f; p.strokeCap = Paint.Cap.ROUND
    c.drawLine(-0.016f, -0.022f, -0.004f, -0.022f, p); c.drawLine(0.004f, 0.002f, 0.015f, 0.002f, p); c.drawLine(-0.010f, 0.026f, 0.0f, 0.026f, p)
    p.style = Paint.Style.FILL
    c.restore()
}

/** A plump water drop with a shine, centred on (x, y). */
private fun waterDrop(c: Canvas, p: Paint, x: Float, y: Float, h: Float) {
    p.color = 0xFF4DA8E8.toInt()
    c.drawPath(Path().apply {
        moveTo(x, y - h * 0.6f)
        cubicTo(x + h * 0.15f, y - h * 0.3f, x + h * 0.5f, y, x + h * 0.5f, y + h * 0.18f)
        cubicTo(x + h * 0.5f, y + h * 0.48f, x + h * 0.25f, y + h * 0.62f, x, y + h * 0.62f)
        cubicTo(x - h * 0.25f, y + h * 0.62f, x - h * 0.5f, y + h * 0.48f, x - h * 0.5f, y + h * 0.18f)
        cubicTo(x - h * 0.5f, y, x - h * 0.15f, y - h * 0.3f, x, y - h * 0.6f); close()
    }, p)
    p.color = 0xCCFFFFFF.toInt()
    c.drawOval(RectF(x - h * 0.3f, y + h * 0.05f, x - h * 0.12f, y + h * 0.35f), p)
}

private fun heart(c: Canvas, p: Paint, x: Float, y: Float, r: Float) {
    p.color = 0xFFE8505B.toInt()
    c.drawPath(Path().apply {
        moveTo(x, y + r * 0.75f)
        cubicTo(x - r * 1.1f, y, x - r * 0.55f, y - r * 0.85f, x, y - r * 0.3f)
        cubicTo(x + r * 0.55f, y - r * 0.85f, x + r * 1.1f, y, x, y + r * 0.75f); close()
    }, p)
    p.color = 0x88FFFFFF.toInt(); c.drawCircle(x - r * 0.4f, y - r * 0.25f, r * 0.14f, p)
}

/** An empty food bowl: "feed me". */
private fun bowl(c: Canvas, p: Paint, x: Float, y: Float, w: Float) {
    p.color = 0xFF8C5A3C.toInt()
    c.drawPath(Path().apply {
        moveTo(x - w * 0.6f, y - w * 0.1f); lineTo(x + w * 0.6f, y - w * 0.1f)
        quadTo(x + w * 0.5f, y + w * 0.45f, x, y + w * 0.45f); quadTo(x - w * 0.5f, y + w * 0.45f, x - w * 0.6f, y - w * 0.1f); close()
    }, p)
    p.color = 0xFF5E3A26.toInt(); c.drawOval(RectF(x - w * 0.6f, y - w * 0.22f, x + w * 0.6f, y + w * 0.02f), p)
    p.color = 0xFFB07A55.toInt(); c.drawOval(RectF(x - w * 0.3f, y + w * 0.08f, x + w * 0.05f, y + w * 0.18f), p)
    p.color = 0xFF2B2118.toInt(); p.style = Paint.Style.STROKE; p.strokeWidth = 0.008f; p.strokeCap = Paint.Cap.ROUND
    c.drawArc(RectF(x - w * 0.15f, y - w * 0.8f, x + w * 0.15f, y - w * 0.45f), 180f, 270f, false, p) // "?"
    p.style = Paint.Style.FILL; c.drawCircle(x, y - w * 0.32f, 0.006f, p)
}

private fun lettuce(c: Canvas, p: Paint, x: Float, y: Float, deg: Float, scale: Float = 1f) {
    c.save(); c.rotate(-30f + deg, x, y); c.scale(scale, scale, x, y)
    p.color = 0xFF6BA368.toInt(); c.drawOval(RectF(x - 0.075f, y - 0.04f, x + 0.075f, y + 0.04f), p)
    p.color = 0xFF9BD08F.toInt(); c.drawOval(RectF(x - 0.055f, y - 0.025f, x + 0.05f, y + 0.02f), p)
    p.color = 0xFF4E8A4B.toInt(); p.style = Paint.Style.STROKE; p.strokeWidth = 0.007f; p.strokeCap = Paint.Cap.ROUND
    c.drawLine(x - 0.07f, y, x + 0.06f, y, p)
    for (i in -1..1) { val vx = x + i * 0.03f; c.drawLine(vx, y, vx + 0.015f, y - 0.022f, p); c.drawLine(vx, y, vx + 0.015f, y + 0.022f, p) }
    p.style = Paint.Style.FILL; c.restore()
}

/** The comic "anger" mark: four bent strokes. */
private fun anger(c: Canvas, p: Paint, x: Float, y: Float, r: Float) {
    p.color = 0xFFE8505B.toInt(); p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.32f; p.strokeCap = Paint.Cap.ROUND
    for (q in 0 until 4) {
        c.save(); c.rotate(q * 90f, x, y)
        c.drawPath(Path().apply { moveTo(x - r, y - r * 0.3f); quadTo(x - r * 0.3f, y - r * 0.3f, x - r * 0.3f, y - r) }, p)
        c.restore()
    }
    p.style = Paint.Style.FILL
}

private fun flame(c: Canvas, p: Paint, x: Float, y: Float, h: Float) {
    p.color = 0xFFF28C28.toInt()
    c.drawPath(Path().apply { moveTo(x, y - h); cubicTo(x + h * 0.6f, y - h * 0.3f, x + h * 0.5f, y + h * 0.4f, x, y + h * 0.4f)
        cubicTo(x - h * 0.5f, y + h * 0.4f, x - h * 0.6f, y - h * 0.3f, x, y - h); close() }, p)
    p.color = 0xFFFFC93C.toInt()
    c.drawCircle(x, y + h * 0.12f, h * 0.22f, p)
}

private fun sparkle(c: Canvas, p: Paint, x: Float, y: Float, r: Float) {
    c.drawPath(Path().apply {
        moveTo(x, y - r); quadTo(x, y, x + r, y); quadTo(x, y, x, y + r); quadTo(x, y, x - r, y); quadTo(x, y, x, y - r); close()
    }, p)
}

/** A gold cup for personal records. */
fun trophy(c: Canvas, p: Paint, x: Float, y: Float, h: Float) {
    p.color = 0xFFFFC93C.toInt()
    c.drawPath(Path().apply { moveTo(x - h * 0.4f, y - h * 0.5f); lineTo(x + h * 0.4f, y - h * 0.5f); quadTo(x + h * 0.38f, y + h * 0.1f, x, y + h * 0.15f)
        quadTo(x - h * 0.38f, y + h * 0.1f, x - h * 0.4f, y - h * 0.5f); close() }, p)
    c.drawRect(x - h * 0.06f, y + h * 0.1f, x + h * 0.06f, y + h * 0.35f, p)
    c.drawRect(x - h * 0.25f, y + h * 0.32f, x + h * 0.25f, y + h * 0.45f, p)
    p.style = Paint.Style.STROKE; p.strokeWidth = h * 0.09f
    c.drawArc(RectF(x - h * 0.6f, y - h * 0.42f, x - h * 0.25f, y - h * 0.05f), 90f, 180f, false, p)
    c.drawArc(RectF(x + h * 0.25f, y - h * 0.42f, x + h * 0.6f, y - h * 0.05f), 270f, 180f, false, p)
    p.style = Paint.Style.FILL
    p.color = 0x88FFFFFF.toInt(); c.drawOval(RectF(x - h * 0.28f, y - h * 0.42f, x - h * 0.14f, y - h * 0.1f), p)
}

/** Meal badge in a [size] box: carrot (snack), lettuce (meal), full bowl (big meal). */
fun drawMealIcon(c: Canvas, size: Float, mealSize: Int) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    c.save(); c.scale(size, size)
    when (mealSize) {
        0 -> carrot(c, p, 0.5f, 0.5f, -35f, 5.8f)
        1 -> lettuce(c, p, 0.5f, 0.5f, -15f, 5.4f)
        else -> { // a full bowl: lettuce and a carrot sticking out
            lettuce(c, p, 0.40f, 0.45f, -10f, 2.4f); carrot(c, p, 0.62f, 0.38f, 30f, 3.0f)
            p.color = 0xFF8C5A3C.toInt()
            c.drawPath(Path().apply { moveTo(0.1f, 0.55f); lineTo(0.9f, 0.55f); quadTo(0.85f, 0.92f, 0.5f, 0.92f); quadTo(0.15f, 0.92f, 0.1f, 0.55f); close() }, p)
            p.color = 0xFFB07A55.toInt(); c.drawOval(RectF(0.22f, 0.66f, 0.42f, 0.72f), p)
        }
    }
    c.restore()
}

fun cavyBitmap(look: CavyLook, px: Int): Bitmap =
    Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { drawCavy(Canvas(it), px.toFloat(), look, 0.25f) }

/** Hairless: skin tones, with darker skin where the coat has patches. */
/** A deeper shade of a colour, for ears. */
private fun darker(c: Int) = Color.rgb(Color.red(c) * 4 / 5, Color.green(c) * 4 / 5, Color.blue(c) * 4 / 5)

private fun skin(k: Coat) = Coat(0xFFEBC3B5.toInt(), 0xFFF5DCD2.toInt(), 0xFFE0A8A0.toInt(), k.patchA?.let { 0xFFC49A8C.toInt() }, k.patchB?.let { 0xFFB08578.toInt() })

/** A round fur patch; later ones are drawn over earlier ones. */
private class Spot(val x: Float, val y: Float, val r: Float, val col: Int)

private fun headSpots(f: Fur, k: Coat, side: Boolean) = buildList {
    k.patchA?.let { add(Spot(0.24f, 0.42f, 0.2f, it)) }
    k.patchB?.let { add(Spot(0.80f, 0.36f, 0.17f, it)) }
    if (f == Fur.TRICOLOUR) add(Spot(0.78f, 0.86f, 0.16f, 0xFFE8893A.toInt()))
    if (f == Fur.NELITO) { // the black back half shows at the sides, and a dark mark by the left ear
        if (!side) { add(Spot(0.02f, 0.80f, 0.24f, 0xFF2E2826.toInt())); add(Spot(0.98f, 0.80f, 0.24f, 0xFF2E2826.toInt())) }
        add(Spot(0.25f, 0.30f, 0.09f, 0xFF4A3A30.toInt()))
    }
    if (f == Fur.OSCAR) add(Spot(0.5f, 0.17f, 0.11f, 0xFF3A2A22.toInt())) // dark crown
}

private fun rearSpots(f: Fur, k: Coat) = when (f) {
    Fur.TRICOLOUR -> listOf(Spot(0.80f, 0.52f, 0.2f, 0xFFE8893A.toInt()), Spot(1.0f, 0.86f, 0.16f, 0xFF3A3330.toInt()))
    Fur.BLACK_WHITE -> listOf(Spot(0.92f, 0.58f, 0.24f, 0xFF3A3330.toInt()))
    Fur.NELITO -> listOf(Spot(1.02f, 0.64f, 0.36f, 0xFF2E2826.toInt())) // white front, black back half
    // Toffee: white near the head, a tan back with dark brown streaks along the top.
    Fur.OSCAR -> listOf(Spot(0.86f, 0.62f, 0.30f, 0xFFD9A066.toInt()), Spot(0.74f, 0.44f, 0.12f, 0xFF4A3426.toInt()), Spot(0.90f, 0.50f, 0.09f, 0xFF5E4030.toInt()))
    else -> listOfNotNull(k.patchB?.let { Spot(0.86f, 0.56f, 0.2f, it) })
}

/** The fur colour at a point, a little darkened like the shaded edge, so hair blends into the coat under it. */
private fun colourAt(spots: List<Spot>, base: Int, x: Float, y: Float): Int {
    val col = spots.lastOrNull { (x - it.x) * (x - it.x) + (y - it.y) * (y - it.y) < it.r * it.r }?.col ?: base
    return col
}

/** Breed hair over the head ([rump] false) or the little body: drawn over the edge so it comes to the front. */
private fun coatHair(c: Canvas, p: Paint, breed: Breed, b: RectF, wave: Float, rump: Boolean, under: Boolean, col: (Float, Float) -> Int) {
    if (under) { // the fluff around the edge, drawn before the fur and shaded with it, so it melts into it
        when (breed) {
            Breed.PERUVIAN, Breed.CORONET -> tufts(c, p, b, wave, col, 0.13f, 24, rump, skirt = rump)
            Breed.TEDDY -> tufts(c, p, b, wave, col, 0.045f, 52, rump, skirt = true, low = 0.75f)
            Breed.ABYSSINIAN -> tufts(c, p, b, wave, col, 0.06f, 30, rump, pointy = true)
            Breed.TEXEL -> tufts(c, p, b, wave, col, 0.09f, 22, rump, skirt = rump)
            else -> {}
        }
        // Little upright tufts: a crown on top of the head (Coronet, White-crested), rough tufts along an Abyssinian back.
        val ups = when {
            !rump && (breed == Breed.CORONET || breed == Breed.CRESTED) -> listOf(Triple(b.centerX(), b.top + 0.03f, if (breed == Breed.CORONET) 1.6f else 1.3f))
            rump && breed == Breed.ABYSSINIAN -> listOf(Triple(0.62f, b.top + 0.03f, 0.7f), Triple(0.80f, b.top + 0.07f, 0.7f))
            else -> emptyList()
        }
        for ((x, y, sz) in ups) { p.color = col(x, y + 0.03f); c.drawPath(cowlick(x, y, sz, wave), p) }
        return
    }
    when (breed) {
        Breed.AMERICAN -> {}
        Breed.PERUVIAN -> {}
        Breed.CORONET -> {}
        Breed.TEDDY -> {}
        Breed.ABYSSINIAN -> {}
        Breed.TEXEL -> { curls(c, p, b, wave, col, rump) }
        Breed.CRESTED -> if (!rump) { p.color = 0xFFFFFFFF.toInt(); c.drawPath(cowlick(b.centerX(), b.top + 0.03f, 1.3f, wave), p) } // the white crest
        Breed.SKINNY -> { // a few soft wrinkles, and a little fuzz on the nose
            p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = 0.008f; p.color = 0x26000000
            if (rump) for (i in 0..2) c.drawArc(RectF(0.52f + 0.07f * i, 0.48f, 0.80f + 0.07f * i, 0.80f), 300f, 60f, false, p)
            else { c.drawArc(RectF(0.36f, 0.20f, 0.64f, 0.30f), 200f, 140f, false, p); c.drawArc(RectF(0.39f, 0.24f, 0.61f, 0.33f), 200f, 140f, false, p) }
            p.style = Paint.Style.FILL
        }
    }
}

/** Full, rounded tufts around the top and sides ([pointy] for spiky rough hair); [skirt] lets hair hang down the sides. */
private fun tufts(c: Canvas, p: Paint, b: RectF, wave: Float, col: (Float, Float) -> Int, len: Float, n: Int, rump: Boolean, skirt: Boolean = false, pointy: Boolean = false, low: Float = 0.35f) {
    val cx = b.centerX(); val cy = b.centerY(); val rx = b.width() / 2; val ry = b.height() / 2
    fun at(a: Double, r: Float) = floatArrayOf(cx + rx * r * kotlin.math.cos(a).toFloat(), cy + ry * r * sin(a).toFloat())
    val w = (PI / n * 1.25)
    val all = Path()
    for (i in 0 until n) {
        val a = (i + 0.5) / n * 2 * PI
        val sa = sin(a).toFloat(); val ca = kotlin.math.cos(a).toFloat()
        if (sa > (if (skirt) 0.7f else low)) continue // none low down by the feet
        if (rump && ca < 0.15f) continue // on the body: only the back and the round rear, not under the head
        val sway = 0.015f * wave * ca
        val hang = if (sa > 0.35f) 0.3f * len * sa else 0f // hanging hair grows longer and falls down
        val tip = at(a + 0.05 * (if (ca >= 0) 1 else -1), 1f + len / ry * 0.5f + 0.02f * (i % 2))
        tip[1] += hang
        val b1 = at(a - w, 0.9f); val b2 = at(a + w, 0.9f)
        val c1 = at(a - w, if (pointy) 1f else 1f + len / ry * 0.45f); val c2 = at(a + w, if (pointy) 1f else 1f + len / ry * 0.4f)
        all.addPath(Path().apply {
            moveTo(b1[0], b1[1])
            quadTo(c1[0] + sway, c1[1] + hang * 0.5f, tip[0] + sway, tip[1])
            quadTo(c2[0] + sway, c2[1] + hang * 0.5f, b2[0], b2[1])
            close()
        })
    }
    p.color = col(cx, cy); c.drawPath(all, p) // the patches are painted over it later
}

/** A little upright tuft of hair (crown, crest, cowlick): three soft flames, swaying a little. */
private fun cowlick(x: Float, y: Float, size: Float, wave: Float): Path = Path().apply {
    for ((deg, len) in listOf(-38f to 0.07f, 0f to 0.10f, 38f to 0.07f)) {
        val a = Math.toRadians((deg - 90f + 4f * wave).toDouble()); val l = len * size; val w = 0.036f * size
        val tx = x + l * kotlin.math.cos(a).toFloat(); val ty = y + l * sin(a).toFloat()
        val nx = -sin(a).toFloat() * w; val ny = kotlin.math.cos(a).toFloat() * w // across the flame
        moveTo(x - nx, y - ny)
        quadTo(x - nx * 0.6f + (tx - x) * 0.6f, y - ny * 0.6f + (ty - y) * 0.6f, tx + 0.012f * size * kotlin.math.cos(a + 1.2).toFloat(), ty + 0.012f * size * sin(a + 1.2).toFloat())
        quadTo(x + nx * 0.8f + (tx - x) * 0.5f, y + ny * 0.8f + (ty - y) * 0.5f, x + nx, y + ny)
        close()
    }
}

/** Texel curls: little loops along the hair and a few on the coat. */
private fun curls(c: Canvas, p: Paint, b: RectF, wave: Float, col: (Float, Float) -> Int, rump: Boolean) {
    val cx = b.centerX(); val cy = b.centerY(); val rx = b.width() / 2; val ry = b.height() / 2
    p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = 0.012f
    for (i in 0 until 20) {
        val a = (i + 0.5) / 20 * 2 * PI
        val sa = sin(a).toFloat(); val ca = kotlin.math.cos(a).toFloat()
        if (sa > (if (rump) 0.7f else 0.35f) || (rump && ca < 0.15f)) continue
        val r = 1.04f + 0.03f * (i % 2)
        val x = cx + rx * r * ca; val y = cy + ry * r * sa + (if (sa > 0.35f) 0.05f * sa else 0f)
        p.color = col(cx + rx * 0.9f * ca, cy + ry * 0.9f * sa)
        c.drawArc(RectF(x - 0.026f, y - 0.026f, x + 0.026f, y + 0.026f), 30f + 40f * wave + 30f * i, 290f, false, p)
        p.color = 0x22000000; p.strokeWidth = 0.004f
        c.drawArc(RectF(x - 0.018f, y - 0.018f, x + 0.018f, y + 0.018f), 30f * i, 220f, false, p); p.strokeWidth = 0.012f
    }
    p.style = Paint.Style.FILL
}

/** Food held at the mouth and turning slowly in 3D while being munched; each bite makes it a bit smaller. */
private fun food3d(c: Canvas, p: Paint, pose: Pose, yaw: Float) {
    val bite = 1f - 0.25f * pose.munch
    val turn = kotlin.math.cos(pose.munch * 2 * PI).toFloat() // -1..1: the food turns around
    val sx = (0.35f + 0.65f * kotlin.math.abs(turn)) * bite
    c.save()
    when (pose.food) {
        2 -> { // a bowl on the floor in front, seen a little from above
            c.translate(0.5f + 0.04f * yaw, 0.86f); c.scale(bite.coerceAtLeast(0.85f), 1f)
            p.color = 0xFF6BA368.toInt(); c.drawOval(RectF(-0.17f, -0.07f, 0.17f, 0.02f), p)
            p.color = 0xFFF28C28.toInt(); c.drawOval(RectF(-0.05f, -0.09f, 0.06f, -0.03f), p)
            p.shader = android.graphics.LinearGradient(0f, -0.02f, 0f, 0.08f, 0xFFB07A55.toInt(), 0xFF6E4630.toInt(), Shader.TileMode.CLAMP)
            c.drawPath(Path().apply { moveTo(-0.19f, -0.02f); lineTo(0.19f, -0.02f); quadTo(0.16f, 0.08f, 0f, 0.08f); quadTo(-0.16f, 0.08f, -0.19f, -0.02f); close() }, p)
            p.shader = null
        }
        1 -> { // a lettuce leaf
            c.translate(0.5f + 0.07f * yaw, 0.74f); c.scale(sx, bite)
            p.shader = RadialGradient(-0.02f, -0.02f, 0.09f, 0xFFA8D98A.toInt(), 0xFF4E8F45.toInt(), Shader.TileMode.CLAMP)
            c.drawOval(RectF(-0.08f, -0.06f, 0.08f, 0.07f), p); p.shader = null
            p.color = 0xFFDFF2C8.toInt(); p.style = Paint.Style.STROKE; p.strokeWidth = 0.008f
            c.drawLine(0f, -0.05f, 0f, 0.06f, p); p.style = Paint.Style.FILL
        }
        else -> { // a carrot, held sideways across the mouth
            c.translate(0.5f + 0.07f * yaw, 0.73f); c.rotate(80f); c.scale(sx, bite)
            p.shader = android.graphics.LinearGradient(-0.03f, 0f, 0.03f, 0f, intArrayOf(0xFFFFB066.toInt(), 0xFFF28C28.toInt(), 0xFFB85E14.toInt()), null, Shader.TileMode.CLAMP)
            c.drawPath(Path().apply { moveTo(-0.03f, -0.09f); quadTo(0f, -0.1f, 0.03f, -0.09f); quadTo(0.025f, 0.02f, 0.004f, 0.09f); quadTo(0f, 0.095f, -0.004f, 0.09f); quadTo(-0.025f, 0.02f, -0.03f, -0.09f); close() }, p)
            p.shader = null
            p.color = 0xFF6BA368.toInt()
            for (a in listOf(-25f, 0f, 25f)) { c.save(); c.rotate(a, 0f, -0.09f); c.drawOval(RectF(-0.012f, -0.15f, 0.012f, -0.09f), p); c.restore() }
        }
    }
    c.restore()
}

/** The raised mouth: nose, the "w" right under it and two bunny teeth coming out from under the w. */
private fun bunnyMouth(c: Canvas, p: Paint, feel: Feeling, wave: Float, shine: Boolean, nose: Int, noseSize: Float, t: Float) {
    // Little animations: munching while eating, a sniffing nose now and then, a yawn when relaxed, chattering teeth when angry.
    val ms = System.currentTimeMillis()
    val eating = feel == Feeling.EATING
    val jaw = when {
        eating -> 0.009f * kotlin.math.abs(sin(2 * PI * t * 8).toFloat())
        feel == Feeling.ANGRY -> 0.006f * kotlin.math.abs(sin(ms / 35.0).toFloat())
        else -> 0f
    }
    val sniff = eating || ms % 5000 < 700
    val noseDy = if (sniff) 0.004f * sin(ms / 45.0).toFloat() else 0f
    val yawnPhase = (ms % 20_000) / 2000f // a yawn takes the first 2 s of every 20 s
    val yawn = if (feel == Feeling.RELAXED && yawnPhase < 1f) sin(PI * yawnPhase).toFloat() else 0f
    c.save(); c.translate(0f, noseDy)
    c.save(); c.scale(noseSize, noseSize, 0.5f, 0.612f) // the tip stays on the w
    p.color = nose
    c.drawPath(Path().apply { moveTo(0.468f, 0.585f); lineTo(0.532f, 0.585f); lineTo(0.5f, 0.617f); close() }, p)
    p.color = 0x99FFFFFF.toInt(); c.drawCircle(0.489f, 0.591f, 0.006f, p)
    c.restore()
    c.restore() // nose sniff
    if (yawn > 0.05f) { // a big open yawn under the w, teeth on top, a little tongue
        p.style = Paint.Style.FILL; p.color = 0xFF8A3A3A.toInt()
        c.drawOval(RectF(0.5f - 0.035f - 0.01f * yawn, 0.632f, 0.5f + 0.035f + 0.01f * yawn, 0.645f + 0.075f * yawn), p)
        p.color = PINK; c.drawOval(RectF(0.475f, 0.645f + 0.045f * yawn, 0.525f, 0.645f + 0.072f * yawn), p)
    }
    p.strokeCap = Paint.Cap.ROUND
    val top = 0.630f
    // An open mouth (hungry, yawning) hangs from the nose by a short line: no "w" over it.
    val open = feel == Feeling.HUNGRY || yawn > 0.05f
    val w = { // drawn last, over the top of the teeth
        p.style = Paint.Style.STROKE; p.color = INK
        p.strokeWidth = 0.011f; c.drawLine(0.5f, 0.617f, 0.5f, if (!open) 0.628f else if (feel == Feeling.HUNGRY) 0.628f else 0.634f, p)
        if (!open) {
            p.strokeWidth = 0.009f
            c.drawArc(RectF(0.462f, 0.600f, 0.5f, 0.640f), 10f, 160f, false, p); c.drawArc(RectF(0.5f, 0.600f, 0.538f, 0.640f), 10f, 160f, false, p)
        }
        p.strokeWidth = 0.011f
    }
    p.style = Paint.Style.STROKE; p.color = INK; p.strokeWidth = 0.011f
    when (feel) {
        Feeling.HUNGRY -> { p.style = Paint.Style.FILL; p.color = 0xFF8A3A3A.toInt(); c.drawOval(RectF(0.474f, 0.626f, 0.526f, 0.678f + 0.008f * wave), p) }
        else -> {
            if (feel == Feeling.ANGRY) { c.drawArc(RectF(0.44f, 0.672f + jaw, 0.56f, 0.727f + jaw), 200f, 140f, false, p) }
            // Two little teeth, flat on top and round at the bottom; only the part below the w shows.
            val h = 0.04f
            val tooth = Path().apply { addRoundRect(RectF(0.472f, top, 0.528f, top + h), floatArrayOf(0.004f, 0.004f, 0.004f, 0.004f, 0.016f, 0.016f, 0.016f, 0.016f), Path.Direction.CW) }
            c.save(); c.clipPath(Path().apply {
                moveTo(0.44f, 0.62f); arcTo(RectF(0.462f, 0.600f, 0.5f, 0.640f), 170f, -160f); arcTo(RectF(0.5f, 0.600f, 0.538f, 0.640f), 170f, -160f)
                lineTo(0.56f, 0.62f); lineTo(0.56f, 0.72f); lineTo(0.44f, 0.72f); close()
            })
            c.translate(0f, jaw) // munching or chattering
            p.style = Paint.Style.FILL; p.color = 0xFFFFFFFF.toInt(); c.drawPath(tooth, p)
            p.style = Paint.Style.STROKE; p.color = INK; p.strokeWidth = 0.006f; c.drawPath(tooth, p)
            p.strokeWidth = 0.004f; c.drawLine(0.5f, top + 0.006f, 0.5f, top + h, p)
            c.restore()
            if (feel == Feeling.THIRSTY) { p.style = Paint.Style.FILL; p.color = PINK; c.drawOval(RectF(0.485f, top + h - 0.004f, 0.515f, top + h + 0.03f + 0.005f * wave), p) }
        }
    }
    w()
    p.style = Paint.Style.FILL
    if (shine) { p.color = 0xCCFFFFFF.toInt(); c.drawCircle(0.5f + 0.012f * noseSize, 0.612f - 0.02f * noseSize, 0.005f, p) }
}

const val OSCAR_EAR = 0xFF5E4030.toInt() // dark brown, like his crown
private const val OLD_OSCAR_EAR = 0xFFC8692A.toInt()
