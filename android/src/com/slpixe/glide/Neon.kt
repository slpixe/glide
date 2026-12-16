package com.slpixe.glide

import android.graphics.*
import android.graphics.drawable.Drawable
import android.view.View
import android.widget.SeekBar
import java.util.Random

/** Small resolution-independent artwork, drawn only while Settings is visible. */
internal val ICE = 0xff30f5ff.toInt()
internal val PINK = 0xffff50c8.toInt()
internal val VIOLET = 0xff9570ff.toInt()

internal fun alpha(rgb: Int, opacity: Int) = (rgb and 0xffffff) or (opacity shl 24)

private fun cut(w: Float, h: Float, n: Float) =
    Path().apply {
        moveTo(0f, n)
        lineTo(n, 0f)
        lineTo(w, 0f)
        lineTo(w, h - n)
        lineTo(w - n, h)
        lineTo(0f, h)
        close()
    }

internal abstract class Artwork : Drawable() {
    override fun setAlpha(value: Int) {}

    override fun setColorFilter(filter: ColorFilter?) {}

    @Deprecated("Required by Drawable") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

internal class Panel(a: Pad, val base: Int, val edge: Int, val lit: Boolean) : Artwork() {
    val unit = a.resources.displayMetrics.density
    val p = Paint(1)

    val perimeter = PathMeasure()

    val glint = Path()

    var progress = -1f

    var path: Path? = null

    var fill: LinearGradient? = null

    override fun onBoundsChange(r: Rect) {
        val w = r.width() / unit - 2
        val h = r.height() / unit - 2
        if (w <= 0 || h <= 0) return
        path = cut(w, h, minOf(h * .23f, 12f))
        fill =
            LinearGradient(
                0f,
                0f,
                w,
                h,
                base,
                if (lit) 0xff100e24.toInt() else 0xff100e23.toInt(),
                Shader.TileMode.CLAMP,
            )
        perimeter.setPath(path, true)
    }

    override fun draw(c: Canvas) {
        val r = bounds
        val w = r.width() / unit - 2
        val h = r.height() / unit - 2
        c.save()
        c.translate(r.left + unit, r.top + unit)
        c.scale(unit, unit)
        val path = this.path
        if (path == null) {
            c.restore()
            return
        }
        p.setStyle(Paint.Style.FILL)
        p.setShader(fill)
        c.drawPath(path, p)
        p.setShader(null)
        p.setStyle(Paint.Style.STROKE)
        if (lit) {
            p.setStrokeWidth(3f)
            p.setColor(alpha(edge, 50))
            c.drawPath(path, p)
        }
        p.setStrokeWidth(1f)
        p.setColor(edge)
        c.drawPath(path, p)
        if (w > 140) {
            p.setColor(if (lit) edge else VIOLET)
            p.setStrokeWidth(2f)
            c.drawLine(14f, 0f, 42f, 0f, p)
            for (i in 0 until 3) c.drawLine(w - 22 - 6 * i, h - 1, w - 19 - 6 * i, h - 5, p)
        }
        if (progress >= 0) {
            val len = perimeter.getLength()
            p.setStrokeCap(Paint.Cap.ROUND)
            for (j in 0 until 8) {
                val end = (progress * len - j * 4 + len) % len
                glint.rewind()
                perimeter.getSegment(maxOf(0f, end - 4), end, glint, true)
                p.setColor(alpha(edge, 34 - j * 4))
                p.setStrokeWidth(5f)
                c.drawPath(glint, p)
                p.setColor(alpha(Color.WHITE, 180 - j * 22))
                p.setStrokeWidth(1.5f)
                c.drawPath(glint, p)
            }
            p.setStrokeCap(Paint.Cap.BUTT)
        }
        c.restore()
    }
}

/** Let Android handle switch gestures and accessibility, draw both layers here. */
internal class Rail(a: Pad, val thumb: Boolean, val on: Boolean, accent: Int) : Artwork() {
    val hue = if (on) accent else 0xff948db9.toInt()
    val unit = a.resources.displayMetrics.density
    val pen = Paint(Paint.ANTI_ALIAS_FLAG)

    val outline = Path()

    override fun getIntrinsicWidth() = Math.round(unit * (if (thumb) 28 else 58))

    override fun getIntrinsicHeight() = Math.round(unit * 28)

    override fun onBoundsChange(r: Rect) {
        val inset = if (thumb) 4f else 1f
        outline.set(
            cut(
                maxOf(0f, r.width() / unit - 2 * inset),
                maxOf(0f, r.height() / unit - 2 * inset),
                if (thumb) 4f else 7f,
            )
        )
        outline.offset(inset, inset)
    }

    override fun draw(c: Canvas) {
        val r = bounds
        c.save()
        c.translate(r.left.toFloat(), r.top.toFloat())
        c.scale(unit, unit)
        val w = r.width() / unit
        val h = r.height() / unit
        pen.setStyle(Paint.Style.FILL)
        if (thumb) {
            pen.setColor(hue)
            c.drawPath(outline, pen)
            pen.setColor(0xff100e25.toInt())
            pen.setStrokeWidth(1.7f)
            for (i in -1..1) c.drawLine(
                w / 2 + i * 4 - 1.4f,
                h / 2 + 4,
                w / 2 + i * 4 + 1.4f,
                h / 2 - 4,
                pen,
            )
        } else {
            pen.setColor(0xff09091b.toInt())
            c.drawPath(outline, pen)
            pen.setColor(alpha(hue, if (on) 34 else 13))
            c.drawPath(outline, pen)
            pen.setStyle(Paint.Style.STROKE)
            if (on) {
                pen.setColor(alpha(hue, 48))
                pen.setStrokeWidth(3f)
                c.drawPath(outline, pen)
            }
            pen.setColor(if (on) hue else 0xff6d6798.toInt())
            pen.setStrokeWidth(1.25f)
            c.drawPath(outline, pen)
            pen.setStrokeCap(Paint.Cap.ROUND)
            pen.setStrokeWidth(1.9f)
            pen.setColor(hue)
            if (on) c.drawLine(16f, h / 2 - 4, 16f, h / 2 + 4, pen)
            else c.drawCircle(w - 16, h / 2, 3.5f, pen)
        }
        c.restore()
    }
}

internal class Glyph(label: String, hue: Int, size: Int) : Artwork() {
    val path = Path()

    val pen = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        setBounds(0, 0, size, size)
        pen.setStyle(Paint.Style.STROKE)
        pen.setColor(hue)
        pen.setStrokeWidth(1.9f)
        pen.setStrokeCap(Paint.Cap.ROUND)
        pen.setStrokeJoin(Paint.Join.ROUND)
        when (label) {
            "Bluetooth" -> {
                path.moveTo(5f, 6f)
                path.lineTo(17.5f, 17f)
                path.lineTo(11.5f, 22f)
                path.lineTo(11.5f, 2f)
                path.lineTo(17.5f, 7f)
                path.lineTo(5f, 18f)
            }
            "Wi-Fi" -> {
                for (r in 6..16 step 5) {
                    path.addArc(12f - r, 20f - r, 12f + r, 20f + r, 230f, 80f)
                }
                path.addCircle(12f, 19f, .9f, Path.Direction.CW)
            }
            "Tailscale" -> {
                path.addCircle(12f, 5f, 2.8f, Path.Direction.CW)
                path.addCircle(4.5f, 18.5f, 2.8f, Path.Direction.CW)
                path.addCircle(19.5f, 18.5f, 2.8f, Path.Direction.CW)
                line(10.6f, 7.5f, 5.9f, 16f)
                line(13.4f, 7.5f, 18.1f, 16f)
                line(7.3f, 18.5f, 16.7f, 18.5f)
            }
            "Colour" -> {
                path.moveTo(12f, 2f)
                path.lineTo(18f, 10f)
                path.cubicTo(22f, 16f, 17f, 22f, 12f, 22f)
                path.cubicTo(7f, 22f, 2f, 16f, 6f, 10f)
                path.close()
                path.moveTo(8.5f, 14f)
                path.quadTo(8.5f, 17f, 11.5f, 18f)
            }
            "Connect" -> {
                path.addArc(2f, 12f, 12f, 22f, 45f, 180f)
                path.addArc(12f, 2f, 22f, 12f, 225f, 180f)
                line(3.46f, 13.46f, 7f, 10f)
                line(10.54f, 20.54f, 14f, 17f)
                line(13.46f, 3.46f, 10f, 7f)
                line(20.54f, 10.54f, 17f, 14f)
                line(8f, 16f, 16f, 8f)
            }
            "Disconnect" -> {
                path.addArc(3f, 3f, 21f, 21f, -48f, 276f)
                line(12f, 2f, 12f, 12f)
            }
            "Remove" -> {
                line(4f, 6f, 20f, 6f)
                line(9f, 3f, 15f, 3f)
                path.moveTo(6f, 9f)
                path.lineTo(7f, 21f)
                path.lineTo(17f, 21f)
                path.lineTo(18f, 9f)
                line(10f, 10f, 10.5f, 17f)
                line(14f, 10f, 13.5f, 17f)
            }
            "Cancel" -> {
                line(5f, 5f, 19f, 19f)
                line(5f, 19f, 19f, 5f)
            }
            "Assign" -> {
                line(3f, 12f, 21f, 12f)
                line(12f, 3f, 12f, 21f)
            }
            else -> {
                line(3f, 7f, 21f, 7f)
                line(16f, 2f, 21f, 7f)
                line(16f, 12f, 21f, 7f)
                line(3f, 17f, 21f, 17f)
                line(3f, 17f, 8f, 12f)
                line(3f, 17f, 8f, 22f)
            }
        }
    }

    fun line(x: Float, y: Float, u: Float, v: Float) {
        path.moveTo(x, y)
        path.lineTo(u, v)
    }

    override fun draw(c: Canvas) {
        c.save()
        c.translate(bounds.left.toFloat(), bounds.top.toFloat())
        c.scale(bounds.width() / 24f, bounds.height() / 24f)
        c.drawPath(path, pen)
        c.restore()
    }
}

internal class Skyline(a: Pad) : View(a) {
    val p = Paint(1)
    val logo = Path()
    val sun = Path()
    val birth = android.os.SystemClock.uptimeMillis()
    val windows = FloatArray(240)
    var count = 0
    var art: Bitmap? = null
    var tab: Panel? = null
    var lights = false
    var forceLights = false

    fun canAnimate(): Boolean {
        return lights && (forceLights || android.animation.ValueAnimator.areAnimatorsEnabled())
    }

    var phase = 0f

    val tick =
        object : Runnable {
            override fun run() {
                if (!isAttachedToWindow || !isShown || !hasWindowFocus() || !canAnimate()) return
                phase = (android.os.SystemClock.uptimeMillis() - birth) % 24000 / 1000f
                tab?.let {
                    it.progress = phase % 8 / 8
                    it.invalidateSelf()
                }
                invalidate()
                postDelayed(this, 40)
            }
        }

    init {
        setContentDescription("Glide")
        stroke(36, 4, 8, 4, 4, 8, 4, 30, 8, 34, 36, 34, 36, 20, 22, 20)
        stroke(49, 4, 49, 34, 75, 34)
        stroke(87, 4, 87, 34)
        stroke(100, 4, 122, 4, 131, 13, 131, 26, 123, 34, 100, 34, 100, 14)
        stroke(173, 4, 144, 4, 144, 34, 173, 34)
        stroke(145, 19, 168, 19)
        sun.addCircle(201f, 36f, 29f, Path.Direction.CW)
    }

    fun animateLights(on: Boolean, force: Boolean) {
        forceLights = force
        invalidate()
        lights = on
        removeCallbacks(tick)
        if (lights) post(tick)
    }

    override fun onWindowFocusChanged(focus: Boolean) {
        super.onWindowFocusChanged(focus)
        removeCallbacks(tick)
        if (focus) post(tick)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    fun stroke(vararg coords: Int) {
        logo.moveTo(coords[0].toFloat(), coords[1].toFloat())
        for (i in 2 until coords.size step 2) logo.lineTo(
            coords[i].toFloat(),
            coords[i + 1].toFloat(),
        )
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        art = null
    }

    fun drawCity(c: Canvas) {
        count = 0
        p.setStyle(Paint.Style.FILL)
        p.setColor(Color.WHITE)
        p.setShader(
            RadialGradient(
                201f,
                39f,
                110f,
                0xffbd227a.toInt(),
                0xff09091b.toInt(),
                Shader.TileMode.CLAMP,
            )
        )
        c.drawRect(0f, 0f, 348f, 82f, p)
        p.setShader(null)
        val rng = Random(45)
        for (i in 0 until 67) {
            p.setColor(alpha(0xffd7caff.toInt(), 60 + rng.nextInt(125)))
            c.drawCircle(
                65f + rng.nextInt(280),
                rng.nextInt(43).toFloat(),
                .3f + rng.nextFloat() * .4f,
                p,
            )
        }
        p.setColor(Color.WHITE)
        p.setShader(
            LinearGradient(0f, 0f, 0f, 15f, 0xff09091b.toInt(), 0x0009091b, Shader.TileMode.CLAMP)
        )
        c.drawRect(0f, 0f, 348f, 15f, p)
        p.setShader(
            LinearGradient(
                0f,
                7f,
                0f,
                56f,
                0xffffcc65.toInt(),
                0xffff178f.toInt(),
                Shader.TileMode.CLAMP,
            )
        )
        c.save()
        c.clipPath(sun)
        c.drawRect(170f, 5f, 232f, 25f, p)
        for (y in 26 until 60 step 5) c.drawRect(
            170f,
            (y).toFloat(),
            232f,
            y + 4 - (y - 26) * .09f,
            p,
        )
        c.restore()
        p.setShader(null)
        for (layer in 0..1) {
            var x = 0
            while (x < 348) {
                val width = 4 + rng.nextInt(8)
                var height = 5 + rng.nextInt(12)
                if (x > 218 && x < 270 || x > 136 && x < 181) height += rng.nextInt(23)
                if (x > 180 && x < 219) height /= 2
                if (layer == 1) height = height * 2 / 3
                val y = 56 - height
                p.setColor(if (layer == 0) 0xff301641.toInt() else 0xff0d0c27.toInt())
                c.drawRect((x).toFloat(), (y).toFloat(), (x + width).toFloat(), 57f, p)
                if (height > 22)
                    c.drawRect(
                        (x + 2).toFloat(),
                        (y - 6).toFloat(),
                        (x + 3).toFloat(),
                        (y).toFloat(),
                        p,
                    )
                p.setColor(if (layer == 0) 0xffa43291.toInt() else 0xff5a3d9a.toInt())
                c.drawRect((x).toFloat(), (y).toFloat(), (x + width).toFloat(), y + .65f, p)
                for (j in y + 3 until 54 step 3) {
                    if (rng.nextBoolean()) {
                        p.setColor(if (layer == 0) 0xff9a46ad.toInt() else 0xff5242a1.toInt())
                        c.drawRect((x + 1).toFloat(), (j).toFloat(), (x + 3).toFloat(), j + .9f, p)
                        if (x > 145 && count + 2 <= windows.size) {
                            windows[count++] = x + 2f
                            windows[count++] = j + .4f
                        }
                    }
                }
                x += width
            }
        }
        p.setShader(
            LinearGradient(
                0f,
                56f,
                0f,
                82f,
                0xff3e135f.toInt(),
                0xff09091b.toInt(),
                Shader.TileMode.CLAMP,
            )
        )
        c.drawRect(0f, 56f, 348f, 82f, p)
        p.setShader(
            LinearGradient(0f, 56f, 0f, 82f, 0xffbe58fb.toInt(), 0x002d2160, Shader.TileMode.CLAMP)
        )
        p.setStrokeWidth(.7f)
        for (x in -900 until 1400 step 27) c.drawLine(
            201 + (x - 201) * .095f,
            56f,
            x.toFloat(),
            82f,
            p,
        )
        for (y in intArrayOf(56, 58, 61, 65, 71, 79)) c.drawLine(
            0f,
            (y).toFloat(),
            348f,
            (y).toFloat(),
            p,
        )
        p.setShader(
            LinearGradient(
                0f,
                0f,
                348f,
                0f,
                intArrayOf(
                    0xff09091b.toInt(),
                    0xe309091b.toInt(),
                    0x0009091b,
                    0x1609091b,
                    0xff09091b.toInt(),
                ),
                floatArrayOf(0f, .24f, .5f, .8f, 1f),
                Shader.TileMode.CLAMP,
            )
        )
        c.drawRect(0f, 0f, 348f, 82f, p)
        p.setShader(null)
        p.setShader(
            LinearGradient(
                185f,
                56f,
                284f,
                56f,
                0x0030f5ff,
                0xcc30f5ff.toInt(),
                Shader.TileMode.CLAMP,
            )
        )
        c.drawRect(185f, 55.5f, 284f, 56.5f, p)
        p.setShader(null)
        c.save()
        c.translate(11f, 21f)
        c.scale(.87f, .94f)
        c.skew(-.23f, 0f)
        p.setStyle(Paint.Style.STROKE)
        p.setStrokeWidth(8f)
        p.setColor(0xff07091b.toInt())
        c.drawPath(logo, p)
        p.setStrokeWidth(5f)
        p.setShader(LinearGradient(0f, 9f, 0f, 35f, 0xffffffff.toInt(), ICE, Shader.TileMode.CLAMP))
        c.drawPath(logo, p)
        p.setShader(null)
        c.restore()
        p.setStyle(Paint.Style.FILL)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (art == null) {
            art = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val base = Canvas(art!!)
            base.scale(w / 348, h / 82)
            drawCity(base)
        }
        c.drawBitmap(art!!, 0f, 0f, null)
        if (!canAnimate()) return
        c.save()
        c.scale(w / 348, h / 82)
        for (i in 0 until count step 2) {
            val x = windows[i]
            val y = windows[i + 1]
            if (x < 164 || x > 262) continue
            val light = maxOf(0.0, Math.sin(phase * Math.PI * (4 + i % 7) / 12 + i * 35.4))
            val glow = (light * light * light * 192).toInt()
            val hue = if (i % 6 == 0) ICE else 0xffff99d2.toInt()
            p.setColor(alpha(hue, glow / 7))
            c.drawCircle((x).toFloat(), (y).toFloat(), 2.25f, p)
            p.setColor(alpha(hue, glow))
            c.drawRect(x - 1, y - .5f, (x + 1).toFloat(), y + .5f, p)
        }
        val f = (phase % 8) / 8
        for (i in 0 until 38) {
            val x = 110 + 192 * f - i
            val fade = maxOf(0f, minOf(1f, Math.min((x - 120) / 35, (270 - x) / 24)))
            p.setColor(alpha(ICE, (fade * (38 - i) * 5).toInt()))
            c.drawRect((x).toFloat(), 55.5f, (x + 1).toFloat(), 56.5f, p)
        }
        val sweep = (phase % 12) * .7f
        if (sweep < 1) {
            c.save()
            c.translate(11f, 21f)
            c.scale(.87f, .94f)
            c.skew(-.23f, 0f)
            val x = sweep * 240 - 30
            p.setColor(Color.WHITE)
            p.setShader(
                LinearGradient(
                    x - 28,
                    0f,
                    x + 28,
                    0f,
                    intArrayOf(0x00ffffff, 0xbfffffff.toInt(), 0x00ffffff),
                    null,
                    Shader.TileMode.CLAMP,
                )
            )
            p.setStyle(Paint.Style.STROKE)
            p.setStrokeWidth(5f)
            c.drawPath(logo, p)
            p.setShader(null)
            p.setStyle(Paint.Style.FILL)
            c.restore()
        }
        c.restore()
    }
}

internal class Meter(a: Pad, val color: Int) : SeekBar(a) {
    val p = Paint(1)
    val unit = resources.displayMetrics.density

    init {
        setBackground(null)
        setThumb(null)
        setProgressDrawable(null)
        setPadding(a.dp(12), 0, a.dp(12), 0)
    }

    override fun onDraw(c: Canvas) {
        c.save()
        c.translate(paddingLeft.toFloat(), height.toFloat() / 2f)
        c.scale(unit, unit)
        val w = (width.toFloat() - getPaddingLeft() - getPaddingRight()) / unit
        val x = w * getProgress() / getMax()
        p.setColor(alpha(color, 40))
        c.drawRect(0f, -8f, (x).toFloat(), 8f, p)
        for (i in 0 until 42) {
            val l = i * w / 42
            p.setColor(if (l < x) color else 0xff363457.toInt())
            c.drawRoundRect(l, -5f, l + w / 42 - 1.7f, 5f, 1f, 1f, p)
        }
        p.setColor(alpha(color, 58))
        c.drawRoundRect(x - 12, -17f, x + 12, 17f, 6f, 6f, p)
        p.setColor(color)
        c.drawRoundRect(x - 8, -14f, x + 8, 14f, 4f, 4f, p)
        p.setColor(0xff080a21.toInt())
        c.drawRoundRect(x - 6, -12f, x + 6, 12f, 3f, 3f, p)
        p.setColor(0xffffffff.toInt())
        c.drawRoundRect(x - 1, -7f, (x + 1).toFloat(), 7f, 1f, 1f, p)
        c.restore()
    }
}
