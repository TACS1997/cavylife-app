package com.cavylife

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader

// Wardrobe drawings, in the same 0..1 box as drawCavy: head top ≈ y 0.22, eyes at (0.37 / 0.63, 0.50), mouth ends ≈ 0.72, feet ≈ 0.9.

private fun Paint.fill(c: Int) = apply { style = Paint.Style.FILL; color = c; shader = null }
private fun Paint.line(c: Int, w: Float) = apply { style = Paint.Style.STROKE; color = c; strokeWidth = w; strokeCap = Paint.Cap.ROUND; shader = null }

/** [c] darker ([f] < 1) or lighter, alpha kept. */
fun shade(c: Int, f: Float): Int {
    fun ch(x: Int) = ((x * f).toInt()).coerceIn(0, 255)
    return (c.toLong() and 0xFF000000L).toInt() or (ch(c shr 16 and 0xFF) shl 16) or (ch(c shr 8 and 0xFF) shl 8) or ch(c and 0xFF)
}

private fun star(cx: Float, cy: Float, r: Float) = Path().apply {
    for (i in 0 until 10) {
        val a = Math.PI / 2 + i * Math.PI / 5
        val rr = if (i % 2 == 0) r else r * 0.45f
        val x = cx + (rr * Math.cos(a)).toFloat(); val y = cy - (rr * Math.sin(a)).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private fun flower(c: Canvas, p: Paint, x: Float, y: Float, r: Float, petal: Int) {
    p.fill(petal)
    for (i in 0 until 5) {
        val a = i * 2 * Math.PI / 5
        c.drawCircle(x + (r * Math.cos(a)).toFloat(), y + (r * Math.sin(a)).toFloat(), r * 0.75f, p)
    }
    p.fill(0xFFFFC93C.toInt()); c.drawCircle(x, y, r * 0.6f, p)
}

/** The scene behind the cavy, a circle filling the box. */
fun drawBackground(c: Canvas, p: Paint, id: String) {
    c.save()
    c.clipPath(Path().apply { addCircle(0.5f, 0.5f, 0.56f, Path.Direction.CW) })
    when (id) {
        "meadow" -> {
            p.fill(0xFFBFE3F5.toInt()); c.drawRect(-0.1f, -0.1f, 1.1f, 1.1f, p)
            p.fill(0xFFFFE07A.toInt()); c.drawCircle(0.16f, 0.16f, 0.09f, p)
            p.fill(0xFF8CCB6E.toInt()); c.drawOval(RectF(-0.3f, 0.62f, 0.7f, 1.3f), p)
            p.fill(0xFF6BA368.toInt()); c.drawOval(RectF(0.3f, 0.66f, 1.3f, 1.3f), p)
            flower(c, p, 0.12f, 0.80f, 0.022f, 0xFFF2A0B0.toInt()); flower(c, p, 0.90f, 0.86f, 0.022f, 0xFFFFFFFF.toInt())
        }
        "kitchen" -> {
            p.fill(0xFFFFF4E0.toInt()); c.drawRect(-0.1f, -0.1f, 1.1f, 1.1f, p)
            p.line(0xFFE8D5B5.toInt(), 0.006f)
            var y = 0.0f; while (y < 0.75f) { c.drawLine(-0.1f, y, 1.1f, y, p); y += 0.1f }
            var x = 0.05f; while (x < 1f) { c.drawLine(x, -0.1f, x, 0.75f, p); x += 0.1f }
            p.fill(0xFFB07A55.toInt()); c.drawRect(-0.1f, 0.75f, 1.1f, 1.1f, p)
            p.fill(0xFF8C5A3C.toInt()); c.drawRect(-0.1f, 0.75f, 1.1f, 0.79f, p)
            p.fill(0xFFE8505B.toInt()); c.drawRoundRect(RectF(0.08f, 0.10f, 0.26f, 0.22f), 0.03f, 0.03f, p) // a little pot on the shelf
            p.fill(0xFF8C5A3C.toInt()); c.drawRect(0.02f, 0.22f, 0.34f, 0.24f, p)
        }
        "beach" -> {
            p.shader = LinearGradient(0f, 0f, 0f, 0.6f, 0xFF8FD3F5.toInt(), 0xFFD8F1FB.toInt(), Shader.TileMode.CLAMP); p.style = Paint.Style.FILL
            c.drawRect(-0.1f, -0.1f, 1.1f, 0.6f, p); p.shader = null
            p.fill(0xFFFFD36B.toInt()); c.drawCircle(0.82f, 0.22f, 0.08f, p)
            p.fill(0xFF4DA8E8.toInt()); c.drawRect(-0.1f, 0.55f, 1.1f, 0.72f, p)
            p.line(0xCCFFFFFF.toInt(), 0.01f); c.drawLine(0.1f, 0.62f, 0.25f, 0.62f, p); c.drawLine(0.6f, 0.66f, 0.8f, 0.66f, p)
            p.fill(0xFFF4DDA8.toInt()); c.drawOval(RectF(-0.3f, 0.68f, 1.3f, 1.4f), p)
        }
        "space" -> {
            p.fill(0xFF1B1F3B.toInt()); c.drawRect(-0.1f, -0.1f, 1.1f, 1.1f, p)
            p.fill(0xFFFFFFFF.toInt())
            for ((x, y) in listOf(0.1f to 0.2f, 0.25f to 0.08f, 0.7f to 0.15f, 0.9f to 0.4f, 0.08f to 0.55f, 0.92f to 0.75f, 0.4f to 0.05f)) c.drawCircle(x, y, 0.008f, p)
            p.fill(0xFFFFC93C.toInt()); c.drawPath(star(0.16f, 0.36f, 0.03f), p)
            p.fill(0xFFA48BD8.toInt()); c.drawCircle(0.80f, 0.18f, 0.07f, p)
            p.line(0xFFFFD36B.toInt(), 0.012f); c.drawOval(RectF(0.68f, 0.15f, 0.92f, 0.21f), p)
            p.fill(0xFF5A5F7A.toInt()); c.drawOval(RectF(-0.2f, 0.82f, 1.2f, 1.3f), p)
        }
        "hay_house" -> {
            p.fill(0xFFF6E7C8.toInt()); c.drawRect(-0.1f, -0.1f, 1.1f, 1.1f, p)
            p.fill(0xFFC99A6B.toInt()) // wooden house with a round door the cavy sits in front of
            c.drawPath(Path().apply { moveTo(0.05f, 0.85f); lineTo(0.05f, 0.35f); lineTo(0.5f, 0.02f); lineTo(0.95f, 0.35f); lineTo(0.95f, 0.85f); close() }, p)
            p.fill(0xFF8C5A3C.toInt()); c.drawPath(Path().apply { moveTo(0.0f, 0.38f); lineTo(0.5f, 0.0f); lineTo(1.0f, 0.38f); lineTo(0.95f, 0.42f); lineTo(0.5f, 0.07f); lineTo(0.05f, 0.42f); close() }, p)
            p.fill(0xFF5E3A26.toInt()); c.drawArc(RectF(0.25f, 0.30f, 0.75f, 0.95f), 180f, 180f, true, p); c.drawRect(0.25f, 0.62f, 0.75f, 0.85f, p)
            p.fill(0xFFE8C468.toInt()); c.drawOval(RectF(-0.2f, 0.80f, 1.2f, 1.2f), p)
            p.line(0xFFC9A040.toInt(), 0.008f)
            for (i in 0 until 12) { val x = i * 0.09f; c.drawLine(x, 0.84f, x + 0.04f, 0.80f, p) }
        }
        "snow" -> {
            p.fill(0xFFCFE6F5.toInt()); c.drawRect(-0.1f, -0.1f, 1.1f, 1.1f, p)
            p.fill(0xFFFFFFFF.toInt()); c.drawOval(RectF(-0.3f, 0.66f, 0.7f, 1.3f), p); c.drawOval(RectF(0.3f, 0.70f, 1.3f, 1.3f), p)
            c.drawCircle(0.86f, 0.62f, 0.06f, p); c.drawCircle(0.86f, 0.51f, 0.045f, p) // a little snowman
            p.fill(0xFFF28C28.toInt()); c.drawPath(Path().apply { moveTo(0.86f, 0.51f); lineTo(0.92f, 0.52f); lineTo(0.86f, 0.53f); close() }, p)
            p.fill(0xFF2B2118.toInt()); c.drawCircle(0.85f, 0.495f, 0.006f, p)
            p.fill(0xFFFFFFFF.toInt()); for ((x, y) in listOf(0.1f to 0.15f, 0.3f to 0.08f, 0.62f to 0.12f, 0.85f to 0.25f, 0.18f to 0.40f, 0.72f to 0.36f, 0.05f to 0.6f)) c.drawCircle(x, y, 0.012f, p)
        }
        "autumn" -> {
            p.fill(0xFFFCE7C8.toInt()); c.drawRect(-0.1f, -0.1f, 1.1f, 1.1f, p)
            p.fill(0xFF8C5A3C.toInt()); c.drawRect(0.80f, 0.20f, 0.86f, 0.80f, p)
            p.fill(0xFFE8893A.toInt()); c.drawCircle(0.83f, 0.20f, 0.16f, p); p.fill(0xFFD9542B.toInt()); c.drawCircle(0.92f, 0.30f, 0.10f, p)
            p.fill(0xFFC9A06B.toInt()); c.drawOval(RectF(-0.3f, 0.74f, 1.3f, 1.4f), p)
            for ((i, xy) in listOf(0.1f to 0.2f, 0.25f to 0.45f, 0.6f to 0.1f, 0.15f to 0.85f, 0.7f to 0.9f, 0.45f to 0.3f).withIndex()) {
                p.fill(if (i % 2 == 0) 0xFFD9542B.toInt() else 0xFFE8B23C.toInt())
                c.save(); c.rotate(i * 50f, xy.first, xy.second); c.drawOval(RectF(xy.first - 0.03f, xy.second - 0.015f, xy.first + 0.03f, xy.second + 0.015f), p); c.restore()
            }
        }
        "gym" -> {
            p.fill(0xFFE3E6EA.toInt()); c.drawRect(-0.1f, -0.1f, 1.1f, 1.1f, p)
            p.fill(0xFF5A5F7A.toInt()); c.drawRect(0.06f, 0.22f, 0.94f, 0.25f, p) // a rack with dumbbells
            for (x in listOf(0.14f, 0.32f, 0.68f, 0.86f)) { c.drawRect(x - 0.05f, 0.18f, x + 0.05f, 0.20f, p); c.drawRoundRect(RectF(x - 0.06f, 0.15f, x - 0.035f, 0.23f), 0.01f, 0.01f, p); c.drawRoundRect(RectF(x + 0.035f, 0.15f, x + 0.06f, 0.23f), 0.01f, 0.01f, p) }
            p.fill(0xFFE8505B.toInt()); c.drawRect(-0.1f, 0.78f, 1.1f, 1.1f, p) // a red mat
            p.fill(0xFFB8323C.toInt()); c.drawRect(-0.1f, 0.78f, 1.1f, 0.80f, p)
        }
        "flower_field" -> {
            p.fill(0xFFD8F1FB.toInt()); c.drawRect(-0.1f, -0.1f, 1.1f, 1.1f, p)
            p.fill(0xFF9BD27E.toInt()); c.drawRect(-0.1f, 0.55f, 1.1f, 1.1f, p)
            val cols = listOf(0xFFF2A0B0, 0xFFFFFFFF, 0xFFA48BD8, 0xFFFFC93C, 0xFFE8505B).map { it.toInt() }
            var i = 0
            for (y in listOf(0.60f, 0.70f, 0.82f, 0.94f)) { var x = if (i % 2 == 0) 0.04f else 0.10f; while (x < 1f) { flower(c, p, x, y, 0.016f + 0.004f * (y - 0.6f) * 10, cols[i % cols.size]); x += 0.14f; i++ } }
        }
        "castle" -> {
            p.fill(0xFFBFE3F5.toInt()); c.drawRect(-0.1f, -0.1f, 1.1f, 1.1f, p)
            p.fill(0xFFB8B4C8.toInt()); c.drawRect(0.12f, 0.30f, 0.88f, 0.80f, p)
            for (x in listOf(0.05f, 0.80f)) c.drawRect(x, 0.14f, x + 0.15f, 0.80f, p)
            for (x in listOf(0.12f, 0.24f, 0.36f, 0.48f, 0.60f, 0.72f)) c.drawRect(x, 0.25f, x + 0.06f, 0.30f, p)
            p.fill(0xFF8E8AA6.toInt()); c.drawPath(Path().apply { moveTo(0.03f, 0.15f); lineTo(0.125f, 0.0f); lineTo(0.22f, 0.15f); close() }, p)
            c.drawPath(Path().apply { moveTo(0.78f, 0.15f); lineTo(0.875f, 0.0f); lineTo(0.97f, 0.15f); close() }, p)
            p.fill(0xFFE8505B.toInt()); c.drawRect(0.125f, -0.06f, 0.18f, -0.02f, p); c.drawRect(0.875f, -0.06f, 0.93f, -0.02f, p)
            p.fill(0xFF8CCB6E.toInt()); c.drawOval(RectF(-0.3f, 0.76f, 1.3f, 1.4f), p)
        }
    }
    p.fill(0)
    c.restore()
}

/** Hats sit on top of the head, centred. */
fun drawHat(c: Canvas, p: Paint, id: String, tint: Int? = null) {
    fun t(d: Long) = tint ?: d.toInt() // the chosen colour (TINTABLE items), else the drawing's own
    fun dk(d: Long) = tint?.let { shade(it, 0.75f) } ?: d.toInt()
    when (id) {
        "party_hat" -> {
            val cone = Path().apply { moveTo(0.37f, 0.27f); lineTo(0.63f, 0.27f); lineTo(0.5f, 0.0f); close() }
            p.fill(t(0xFFA48BD8)); c.drawPath(cone, p)
            c.save(); c.clipPath(cone); p.fill(0xFFFFC93C.toInt())
            for (y in listOf(0.07f, 0.15f, 0.23f)) c.drawRect(0.3f, y, 0.7f, y + 0.035f, p)
            c.restore()
            p.fill(0xFFE8505B.toInt()); c.drawCircle(0.5f, 0.0f, 0.03f, p)
        }
        "beanie" -> {
            p.fill(t(0xFF4DA8E8)); c.drawArc(RectF(0.31f, 0.10f, 0.69f, 0.44f), 180f, 180f, true, p)
            p.fill(dk(0xFF2F7FB8)); c.drawRoundRect(RectF(0.30f, 0.24f, 0.70f, 0.30f), 0.03f, 0.03f, p)
            p.fill(0xFFFFFFFF.toInt()); c.drawCircle(0.5f, 0.10f, 0.035f, p)
        }
        "chef_hat" -> {
            p.fill(0xFFFFFFFF.toInt())
            c.drawCircle(0.42f, 0.13f, 0.065f, p); c.drawCircle(0.58f, 0.13f, 0.065f, p); c.drawCircle(0.5f, 0.09f, 0.075f, p)
            c.drawRoundRect(RectF(0.38f, 0.13f, 0.62f, 0.28f), 0.02f, 0.02f, p)
            p.line(0x33000000, 0.006f); c.drawLine(0.38f, 0.24f, 0.62f, 0.24f, p)
        }
        "flower_crown" -> {
            p.line(0xFF6BA368.toInt(), 0.014f); c.drawArc(RectF(0.30f, 0.18f, 0.70f, 0.38f), 195f, 150f, false, p)
            val cols = listOf(0xFFF2A0B0, 0xFFFFFFFF, 0xFFA48BD8, 0xFFFFC93C, 0xFFF2A0B0).map { it.toInt() }
            for ((i, x) in listOf(0.32f, 0.41f, 0.5f, 0.59f, 0.68f).withIndex()) flower(c, p, x, if (i == 2) 0.17f else if (i % 4 == 0) 0.235f else 0.19f, 0.022f, cols[i])
        }
        "cowboy_hat" -> {
            // Crown with a dent on top (two bumps), narrower than the head.
            p.fill(t(0xFFB07A48)); c.drawPath(Path().apply {
                moveTo(0.385f, 0.255f); lineTo(0.395f, 0.125f); quadTo(0.40f, 0.075f, 0.45f, 0.08f)
                quadTo(0.50f, 0.105f, 0.55f, 0.08f); quadTo(0.60f, 0.075f, 0.605f, 0.125f); lineTo(0.615f, 0.255f); close()
            }, p)
            p.fill(0x22000000); c.drawPath(Path().apply { moveTo(0.47f, 0.095f); quadTo(0.50f, 0.11f, 0.53f, 0.095f); lineTo(0.52f, 0.17f); quadTo(0.50f, 0.18f, 0.48f, 0.17f); close() }, p) // the crease
            p.fill(0xFF4A2E1E.toInt()); c.drawRect(0.388f, 0.195f, 0.612f, 0.228f, p) // band
            // Brim: a smile shape, ends curled up, a little wider than the head top.
            p.fill(dk(0xFF9C6B3F)); c.drawPath(Path().apply {
                moveTo(0.25f, 0.175f); quadTo(0.29f, 0.245f, 0.5f, 0.25f); quadTo(0.71f, 0.245f, 0.75f, 0.175f)
                quadTo(0.76f, 0.255f, 0.66f, 0.28f); quadTo(0.5f, 0.30f, 0.34f, 0.28f); quadTo(0.24f, 0.255f, 0.25f, 0.175f); close()
            }, p)
            p.line(0x33000000, 0.006f); c.drawPath(Path().apply { moveTo(0.29f, 0.215f); quadTo(0.5f, 0.27f, 0.71f, 0.215f) }, p)
        }
        "witch_hat" -> {
            p.fill(t(0xFF5B3F8C))
            c.drawPath(Path().apply { moveTo(0.38f, 0.26f); lineTo(0.62f, 0.26f); quadTo(0.58f, 0.1f, 0.66f, -0.02f); quadTo(0.48f, 0.08f, 0.38f, 0.26f); close() }, p)
            c.drawOval(RectF(0.24f, 0.23f, 0.76f, 0.30f), p)
            p.fill(0xFFFFC93C.toInt()); c.drawRect(0.40f, 0.215f, 0.60f, 0.245f, p)
            c.drawPath(star(0.52f, 0.14f, 0.025f), p)
        }
        "crown" -> {
            p.fill(0xFFFFC93C.toInt())
            c.drawPath(Path().apply {
                moveTo(0.36f, 0.28f); lineTo(0.36f, 0.12f); lineTo(0.43f, 0.19f); lineTo(0.5f, 0.08f); lineTo(0.57f, 0.19f); lineTo(0.64f, 0.12f); lineTo(0.64f, 0.28f); close()
            }, p)
            p.fill(0xFFE8505B.toInt()); c.drawCircle(0.5f, 0.22f, 0.02f, p)
            p.fill(0xFF4DA8E8.toInt()); c.drawCircle(0.41f, 0.235f, 0.014f, p); c.drawCircle(0.59f, 0.235f, 0.014f, p)
            p.fill(0x88FFFFFF.toInt()); c.drawRect(0.36f, 0.255f, 0.64f, 0.265f, p)
        }
        "santa_hat" -> {
            p.fill(t(0xFFE8505B)); c.drawPath(Path().apply { moveTo(0.34f, 0.26f); quadTo(0.42f, 0.02f, 0.70f, 0.08f); quadTo(0.60f, 0.12f, 0.66f, 0.26f); close() }, p)
            p.fill(0xFFFFFFFF.toInt()); c.drawRoundRect(RectF(0.31f, 0.22f, 0.69f, 0.29f), 0.035f, 0.035f, p); c.drawCircle(0.71f, 0.09f, 0.035f, p)
        }
        "antlers" -> {
            p.line(0xFF8C5A3C.toInt(), 0.022f)
            for (d in listOf(-1f, 1f)) {
                val x = 0.5f + 0.12f * d
                c.drawPath(Path().apply { moveTo(x, 0.25f); quadTo(x + 0.02f * d, 0.12f, x + 0.10f * d, 0.04f) }, p)
                c.drawLine(x + 0.03f * d, 0.15f, x + 0.10f * d, 0.13f, p); c.drawLine(x + 0.01f * d, 0.20f, x - 0.04f * d, 0.12f, p)
            }
            p.fill(0xFF6BA368.toInt()); c.drawOval(RectF(0.40f, 0.235f, 0.47f, 0.265f), p); c.drawOval(RectF(0.53f, 0.235f, 0.60f, 0.265f), p)
            p.fill(0xFFE8505B.toInt()); c.drawCircle(0.5f, 0.25f, 0.018f, p)
        }
        "pumpkin_hat" -> {
            p.fill(0xFFF28C28.toInt()); c.drawOval(RectF(0.33f, 0.08f, 0.67f, 0.29f), p)
            p.line(0xFFD9701C.toInt(), 0.008f); c.drawOval(RectF(0.41f, 0.08f, 0.59f, 0.29f), p); c.drawLine(0.5f, 0.09f, 0.5f, 0.28f, p)
            p.fill(0xFF6BA368.toInt()); c.drawRoundRect(RectF(0.485f, 0.03f, 0.515f, 0.10f), 0.01f, 0.01f, p)
            p.line(0xFF6BA368.toInt(), 0.008f); c.drawArc(RectF(0.50f, 0.02f, 0.58f, 0.08f), 180f, 160f, false, p)
        }
        "bunny_ears" -> {
            p.line(0xFFF2A0B0.toInt(), 0.016f); c.drawArc(RectF(0.30f, 0.16f, 0.70f, 0.40f), 200f, 140f, false, p)
            for ((x, r) in listOf(0.42f to -10f, 0.58f to 10f)) {
                c.save(); c.rotate(r, x, 0.20f)
                p.fill(0xFFFFFFFF.toInt()); c.drawOval(RectF(x - 0.045f, -0.08f, x + 0.045f, 0.22f), p)
                p.fill(0xFFF2A0B0.toInt()); c.drawOval(RectF(x - 0.022f, -0.04f, x + 0.022f, 0.18f), p)
                c.restore()
            }
        }
        "cap" -> {
            p.fill(t(0xFF4DA8E8)); c.drawArc(RectF(0.32f, 0.10f, 0.68f, 0.40f), 180f, 180f, true, p)
            p.fill(dk(0xFF2F7FB8)); c.drawOval(RectF(0.30f, 0.225f, 0.70f, 0.29f), p)
            p.fill(0xFFFFFFFF.toInt()); c.drawCircle(0.5f, 0.11f, 0.014f, p)
            p.line(0x55FFFFFF, 0.006f); c.drawLine(0.5f, 0.12f, 0.5f, 0.25f, p)
        }
        "sweatband" -> {
            p.fill(t(0xFF3CBFA8)); c.drawRoundRect(RectF(0.20f, 0.29f, 0.80f, 0.345f), 0.03f, 0.03f, p)
            p.fill(0xCCFFFFFF.toInt()); c.drawRect(0.21f, 0.31f, 0.79f, 0.322f, p)
        }
        "strawberry_hat" -> {
            p.fill(0xFFE8505B.toInt()); c.drawPath(Path().apply { moveTo(0.34f, 0.24f); quadTo(0.5f, 0.32f, 0.66f, 0.24f); quadTo(0.62f, 0.02f, 0.5f, 0.02f); quadTo(0.38f, 0.02f, 0.34f, 0.24f); close() }, p)
            p.fill(0xFFFFE07A.toInt()); for ((x, y) in listOf(0.42f to 0.10f, 0.5f to 0.15f, 0.58f to 0.10f, 0.40f to 0.20f, 0.5f to 0.24f, 0.60f to 0.20f, 0.47f to 0.06f)) c.drawOval(RectF(x - 0.006f, y - 0.009f, x + 0.006f, y + 0.009f), p)
            p.fill(0xFF6BA368.toInt()); for (a in listOf(-40f, 0f, 40f)) { c.save(); c.rotate(a, 0.5f, 0.03f); c.drawOval(RectF(0.48f, -0.04f, 0.52f, 0.04f), p); c.restore() }
        }
        "top_hat" -> {
            p.fill(0xFF2B2118.toInt()); c.drawRect(0.39f, 0.02f, 0.61f, 0.25f, p); c.drawOval(RectF(0.28f, 0.22f, 0.72f, 0.29f), p)
            p.fill(t(0xFFE8505B)); c.drawRect(0.39f, 0.18f, 0.61f, 0.215f, p)
            p.fill(0x33FFFFFF); c.drawRect(0.41f, 0.04f, 0.44f, 0.17f, p)
        }
        "ear_bow" -> {
            p.fill(t(0xFFF27BA8))
            c.drawPath(Path().apply { moveTo(0.72f, 0.22f); lineTo(0.63f, 0.16f); lineTo(0.64f, 0.28f); close() }, p)
            c.drawPath(Path().apply { moveTo(0.72f, 0.22f); lineTo(0.81f, 0.16f); lineTo(0.80f, 0.28f); close() }, p)
            p.fill(dk(0xFFD9558A)); c.drawCircle(0.72f, 0.22f, 0.022f, p)
        }
    }
    p.fill(0)
}

/** Glasses and the like, over the eyes. */
fun drawFace(c: Canvas, p: Paint, id: String, tint: Int? = null) {
    fun t(d: Long) = tint ?: d.toInt() // the chosen colour (TINTABLE items), else the drawing's own
    fun dk(d: Long) = tint?.let { shade(it, 0.75f) } ?: d.toInt()
    when (id) {
        "glasses" -> {
            p.line(t(0xFF3A3330), 0.012f)
            c.drawCircle(0.37f, 0.50f, 0.06f, p); c.drawCircle(0.63f, 0.50f, 0.06f, p); c.drawArc(RectF(0.43f, 0.47f, 0.57f, 0.53f), 200f, 140f, false, p)
            c.drawLine(0.31f, 0.49f, 0.22f, 0.46f, p); c.drawLine(0.69f, 0.49f, 0.78f, 0.46f, p)
        }
        "sunglasses" -> {
            p.fill(t(0xFF2B2118))
            c.drawRoundRect(RectF(0.29f, 0.45f, 0.46f, 0.55f), 0.04f, 0.04f, p); c.drawRoundRect(RectF(0.54f, 0.45f, 0.71f, 0.55f), 0.04f, 0.04f, p)
            p.line(t(0xFF2B2118), 0.014f); c.drawLine(0.46f, 0.48f, 0.54f, 0.48f, p); c.drawLine(0.29f, 0.48f, 0.21f, 0.45f, p); c.drawLine(0.71f, 0.48f, 0.79f, 0.45f, p)
            p.fill(0x66FFFFFF); c.drawOval(RectF(0.31f, 0.465f, 0.36f, 0.49f), p); c.drawOval(RectF(0.56f, 0.465f, 0.61f, 0.49f), p)
        }
        "monocle" -> {
            p.line(0xFFFFC93C.toInt(), 0.012f); c.drawCircle(0.63f, 0.50f, 0.065f, p)
            p.fill(0x33BFE3F5); c.drawCircle(0.63f, 0.50f, 0.06f, p)
            p.line(0xFFFFC93C.toInt(), 0.005f); c.drawPath(Path().apply { moveTo(0.67f, 0.555f); quadTo(0.70f, 0.70f, 0.62f, 0.78f) }, p)
        }
        "star_glasses" -> {
            p.fill(0xFFF2A0B0.toInt()); c.drawPath(star(0.37f, 0.50f, 0.085f), p); c.drawPath(star(0.63f, 0.50f, 0.085f), p)
            p.fill(0x88FFFFFF.toInt()); c.drawCircle(0.35f, 0.48f, 0.015f, p); c.drawCircle(0.61f, 0.48f, 0.015f, p)
            p.line(0xFFE8505B.toInt(), 0.01f); c.drawLine(0.45f, 0.50f, 0.55f, 0.50f, p)
        }
        "rainbow_glasses" -> {
            p.style = Paint.Style.STROKE; p.strokeWidth = 0.016f; p.strokeCap = Paint.Cap.ROUND
            p.shader = LinearGradient(0.28f, 0f, 0.72f, 0f, intArrayOf(0xFFE8505B.toInt(), 0xFFF28C28.toInt(), 0xFFFFC93C.toInt(), 0xFF6BC57A.toInt(), 0xFF4DA8E8.toInt(), 0xFFA48BD8.toInt()), null, Shader.TileMode.CLAMP)
            c.drawCircle(0.37f, 0.50f, 0.062f, p); c.drawCircle(0.63f, 0.50f, 0.062f, p); c.drawLine(0.43f, 0.49f, 0.57f, 0.49f, p)
            p.shader = null
            p.fill(0x22FFFFFF); c.drawCircle(0.37f, 0.50f, 0.055f, p); c.drawCircle(0.63f, 0.50f, 0.055f, p)
        }
        "heart_glasses" -> {
            for (x in listOf(0.37f, 0.63f)) {
                val h = Path().apply { moveTo(x, 0.565f); cubicTo(x - 0.11f, 0.50f, x - 0.06f, 0.42f, x, 0.465f); cubicTo(x + 0.06f, 0.42f, x + 0.11f, 0.50f, x, 0.565f); close() }
                p.fill(0xFFE8505B.toInt()); c.drawPath(h, p)
                p.fill(0x66FFFFFF); c.drawCircle(x - 0.03f, 0.475f, 0.012f, p)
            }
            p.line(0xFFB8323C.toInt(), 0.01f); c.drawLine(0.45f, 0.48f, 0.55f, 0.48f, p)
        }
    }
    p.fill(0)
}

/** Bow ties, scarves and medals, on the chest under the mouth. */
fun drawNeck(c: Canvas, p: Paint, id: String, tint: Int? = null) {
    fun t(d: Long) = tint ?: d.toInt() // the chosen colour (TINTABLE items), else the drawing's own
    fun dk(d: Long) = tint?.let { shade(it, 0.75f) } ?: d.toInt()
    when (id) {
        "bow_tie" -> {
            p.fill(t(0xFFE8505B))
            c.drawPath(Path().apply { moveTo(0.5f, 0.775f); lineTo(0.40f, 0.735f); lineTo(0.40f, 0.815f); close() }, p)
            c.drawPath(Path().apply { moveTo(0.5f, 0.775f); lineTo(0.60f, 0.735f); lineTo(0.60f, 0.815f); close() }, p)
            p.fill(dk(0xFFB8323C)); c.drawCircle(0.5f, 0.775f, 0.02f, p)
        }
        "scarf" -> {
            p.fill(t(0xFFE8505B)); c.drawRoundRect(RectF(0.27f, 0.735f, 0.73f, 0.80f), 0.03f, 0.03f, p)
            c.drawRoundRect(RectF(0.56f, 0.77f, 0.64f, 0.90f), 0.02f, 0.02f, p)
            p.fill(0xFFFFFFFF.toInt()); for (x in listOf(0.33f, 0.45f, 0.67f)) c.drawRect(x, 0.735f, x + 0.03f, 0.80f, p)
            c.drawRect(0.56f, 0.84f, 0.64f, 0.86f, p)
        }
        "bandana" -> {
            p.fill(t(0xFF4DA8E8)); c.drawPath(Path().apply { moveTo(0.32f, 0.74f); lineTo(0.68f, 0.74f); lineTo(0.5f, 0.88f); close() }, p)
            p.fill(0xFFFFFFFF.toInt()); for ((x, y) in listOf(0.42f to 0.77f, 0.5f to 0.80f, 0.58f to 0.77f, 0.5f to 0.845f)) c.drawCircle(x, y, 0.009f, p)
        }
        "pearls" -> {
            for (i in 0..8) {
                val a = Math.toRadians(20.0 + i * 17.5); val x = 0.5f - (0.15f * Math.cos(a)).toFloat(); val y = 0.72f + (0.07f * Math.sin(a)).toFloat()
                p.fill(0xFFE9DFF2.toInt()); c.drawCircle(x, y, 0.019f, p)
                p.line(0xFF9C8FB0.toInt(), 0.004f); c.drawCircle(x, y, 0.019f, p)
                p.fill(0xCCFFFFFF.toInt()); c.drawCircle(x - 0.006f, y - 0.006f, 0.006f, p)
            }
            p.fill(0x22000000); for (i in 0..8) { val a = Math.toRadians(20.0 + i * 17.5); c.drawCircle(0.5f - (0.15f * Math.cos(a)).toFloat() + 0.005f, 0.72f + (0.07f * Math.sin(a)).toFloat() + 0.006f, 0.007f, p) }
        }
        "medal" -> {
            p.fill(0xFF4DA8E8.toInt()); c.drawPath(Path().apply { moveTo(0.40f, 0.73f); lineTo(0.47f, 0.73f); lineTo(0.52f, 0.82f); lineTo(0.47f, 0.84f); close() }, p)
            p.fill(0xFFE8505B.toInt()); c.drawPath(Path().apply { moveTo(0.60f, 0.73f); lineTo(0.53f, 0.73f); lineTo(0.48f, 0.82f); lineTo(0.53f, 0.84f); close() }, p)
            p.fill(0xFFFFC93C.toInt()); c.drawCircle(0.5f, 0.86f, 0.045f, p)
            p.fill(0xFFE8A93C.toInt()); c.drawPath(star(0.5f, 0.86f, 0.028f), p)
        }
        "whistle" -> {
            p.line(0xFF4DA8E8.toInt(), 0.008f); c.drawPath(Path().apply { moveTo(0.36f, 0.73f); quadTo(0.5f, 0.86f, 0.64f, 0.73f) }, p)
            p.fill(0xFFC9CED6.toInt()); c.drawRoundRect(RectF(0.46f, 0.80f, 0.57f, 0.85f), 0.02f, 0.02f, p); c.drawCircle(0.47f, 0.84f, 0.028f, p)
            p.fill(0x66FFFFFF); c.drawCircle(0.462f, 0.83f, 0.008f, p)
        }
        "lettuce_scarf" -> {
            p.fill(0xFF8CCB6E.toInt())
            for (i in 0..6) c.drawCircle(0.30f + i * 0.067f, 0.765f + 0.008f * (i % 2), 0.042f, p)
            p.fill(0xFF6BA368.toInt()); c.drawOval(RectF(0.55f, 0.78f, 0.65f, 0.90f), p)
            p.line(0xFFDFF2C8.toInt(), 0.005f); for (i in 0..6) c.drawLine(0.30f + i * 0.067f, 0.74f, 0.30f + i * 0.067f, 0.79f, p)
        }
        "bell_collar" -> {
            p.fill(t(0xFFE8505B)); c.drawRoundRect(RectF(0.30f, 0.735f, 0.70f, 0.775f), 0.02f, 0.02f, p)
            p.fill(0xFFFFC93C.toInt()); c.drawCircle(0.5f, 0.81f, 0.038f, p)
            p.line(0xFFC99A2B.toInt(), 0.006f); c.drawLine(0.47f, 0.815f, 0.53f, 0.815f, p)
            p.fill(0xFF8C6A1C.toInt()); c.drawCircle(0.5f, 0.83f, 0.008f, p)
            p.fill(0x88FFFFFF.toInt()); c.drawCircle(0.488f, 0.795f, 0.009f, p)
        }
        "gold_chain" -> {
            p.line(0xFFE8B23C.toInt(), 0.009f)
            for (i in 0..9) {
                val a = Math.toRadians(15.0 + i * 16.7); val x = 0.5f - (0.16f * Math.cos(a)).toFloat(); val y = 0.725f + (0.08f * Math.sin(a)).toFloat()
                c.drawOval(RectF(x - 0.016f, y - 0.010f, x + 0.016f, y + 0.010f), p)
            }
            p.fill(0xFFFFC93C.toInt()); c.drawCircle(0.5f, 0.84f, 0.035f, p)
            p.fill(0xFFE8A93C.toInt()); c.drawPath(star(0.5f, 0.84f, 0.02f), p)
        }
    }
    p.fill(0)
}

/** A toy or friend at the cavy's side (bottom left). */
fun drawToy(c: Canvas, p: Paint, id: String) {
    c.save(); c.scale(1.35f, 1.35f, 0.1f, 0.93f) // a bit bigger, standing on the floor
    when (id) {
        "ball" -> {
            p.fill(0xFFE8505B.toInt()); c.drawCircle(0.08f, 0.85f, 0.07f, p)
            p.fill(0xFFFFFFFF.toInt()); c.drawRect(0.01f, 0.835f, 0.15f, 0.865f, p)
            p.fill(0x66FFFFFF); c.drawCircle(0.06f, 0.81f, 0.015f, p)
        }
        "carrot_pillow" -> {
            p.fill(0xFFF28C28.toInt())
            c.drawPath(Path().apply { moveTo(-0.04f, 0.80f); quadTo(0.10f, 0.76f, 0.22f, 0.86f); quadTo(0.10f, 0.94f, -0.04f, 0.90f); close() }, p)
            p.fill(0xFF6BA368.toInt()); c.drawOval(RectF(-0.08f, 0.78f, 0.0f, 0.84f), p); c.drawOval(RectF(-0.09f, 0.84f, -0.01f, 0.90f), p)
            p.line(0xFFC8692A.toInt(), 0.008f); c.drawLine(0.06f, 0.82f, 0.08f, 0.86f, p); c.drawLine(0.12f, 0.83f, 0.14f, 0.87f, p)
        }
        "tunnel" -> {
            p.fill(0xFF6BA368.toInt()); c.drawArc(RectF(-0.08f, 0.70f, 0.24f, 1.02f), 180f, 180f, true, p)
            p.fill(0xFF2E4A2C.toInt()); c.drawArc(RectF(-0.02f, 0.76f, 0.18f, 0.98f), 180f, 180f, true, p)
            p.line(0xFF8CCB6E.toInt(), 0.008f); c.drawArc(RectF(-0.05f, 0.73f, 0.21f, 0.99f), 200f, 60f, false, p)
        }
        "bird" -> {
            // Hops a little and now and then turns to look the other way.
            val ms = System.currentTimeMillis()
            val hop = (ms % 2600L).let { if (it < 300) -0.025f * kotlin.math.sin(it / 300.0 * Math.PI).toFloat() else 0f }
            val back = (ms / 1000) % 14 in 9..12
            c.translate(0f, hop)
            if (back) c.scale(-1f, 1f, 0.09f, 0f)
            p.fill(0xFFFFD36B.toInt()); c.drawOval(RectF(0.0f, 0.78f, 0.14f, 0.90f), p)
            p.fill(0xFFE8B23C.toInt()); c.drawOval(RectF(0.04f, 0.83f, 0.11f, 0.88f), p)
            p.fill(0xFFF28C28.toInt()); c.drawPath(Path().apply { moveTo(0.14f, 0.82f); lineTo(0.18f, 0.835f); lineTo(0.14f, 0.85f); close() }, p)
            p.fill(0xFF2B2118.toInt()); c.drawCircle(0.11f, 0.815f, 0.008f, p)
            p.fill(0xFFF28C28.toInt()); c.drawRect(0.05f, 0.90f, 0.058f, 0.93f, p); c.drawRect(0.08f, 0.90f, 0.088f, 0.93f, p)
        }
        "dumbbell" -> {
            p.fill(0xFF9AA0A8.toInt()); c.drawRect(0.0f, 0.875f, 0.18f, 0.89f, p)
            p.fill(0xFF3A3F4A.toInt()); for (x in listOf(-0.02f, 0.155f)) c.drawRoundRect(RectF(x, 0.83f, x + 0.045f, 0.93f), 0.012f, 0.012f, p)
            p.fill(0x44FFFFFF); c.drawRect(-0.01f, 0.84f, 0.0f, 0.90f, p)
        }
        "stopwatch" -> {
            p.fill(0xFF9AA0A8.toInt()); c.drawRect(0.075f, 0.74f, 0.105f, 0.77f, p)
            p.fill(0xFFE8505B.toInt()); c.drawCircle(0.09f, 0.85f, 0.075f, p)
            p.fill(0xFFFFFFFF.toInt()); c.drawCircle(0.09f, 0.85f, 0.058f, p)
            p.line(0xFF2B2118.toInt(), 0.008f); c.drawLine(0.09f, 0.85f, 0.09f, 0.81f, p); c.drawLine(0.09f, 0.85f, 0.115f, 0.86f, p)
        }
        "cucumber" -> {
            p.fill(0xFF4E8C3E.toInt()); c.drawRoundRect(RectF(-0.04f, 0.84f, 0.20f, 0.92f), 0.04f, 0.04f, p)
            p.fill(0xFF6BA368.toInt()); for (x in listOf(0.0f, 0.06f, 0.12f)) c.drawCircle(x, 0.86f, 0.006f, p)
            p.fill(0xFFDFF2C8.toInt()); c.drawCircle(0.22f, 0.90f, 0.035f, p)
            p.fill(0xFFB8DC9C.toInt()); c.drawCircle(0.22f, 0.90f, 0.02f, p)
        }
        "teddy" -> {
            p.fill(0xFFB5763A.toInt())
            c.drawCircle(0.03f, 0.72f, 0.025f, p); c.drawCircle(0.15f, 0.72f, 0.025f, p) // ears
            c.drawOval(RectF(0.0f, 0.80f, 0.18f, 0.93f), p); c.drawCircle(0.09f, 0.76f, 0.055f, p)
            c.drawCircle(0.01f, 0.86f, 0.025f, p); c.drawCircle(0.17f, 0.86f, 0.025f, p)
            p.fill(0xFFE8C9A0.toInt()); c.drawOval(RectF(0.065f, 0.765f, 0.115f, 0.80f), p); c.drawOval(RectF(0.05f, 0.84f, 0.13f, 0.91f), p)
            p.fill(0xFF2B2118.toInt()); c.drawCircle(0.072f, 0.75f, 0.007f, p); c.drawCircle(0.108f, 0.75f, 0.007f, p); c.drawCircle(0.09f, 0.775f, 0.008f, p)
        }
    }
    p.fill(0)
    c.restore()
}
