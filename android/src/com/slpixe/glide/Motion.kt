package com.slpixe.glide

import kotlin.math.*

class Motion(private val out: Output) {
    interface Output {
        fun report(buttons: Int, x: Int, y: Int, wheel: Int, pan: Int)

        fun swap(direction: Int)

        fun settings()
    }

    @JvmField var speed = 1.6f
    @JvmField var scroll = 1f
    @JvmField var reverse = false
    @JvmField var acceleration = true
    @JvmField var navigation = true
    // Lock the first deliberate two-finger movement until the fingers lift.
    private var axis = 0
    // Delay button 4 or 5 until lift so a third finger can switch devices instead.
    private var pending = 0
    private var x = 0f
    private var y = 0f
    private var startX = 0f
    private var startY = 0f
    private var rx = 0f
    private var ry = 0f
    private var distance = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var start = 0L
    private var lastTap = -1000L
    private var peak = 0
    private var held = false
    val dragging: Boolean get() = held
    private var done = false
    private var second = false

    fun begin(a: Float, b: Float, now: Long) {
        second = now - lastTap < 320 && hypot(a - lastX, b - lastY) < 40
        lastTap = -1000
        axis = 0
        pending = 0
        peak = 1
        start = now
        done = false
        distance = 0f
        rebase(1, a, b)
    }

    fun rebase(count: Int, a: Float, b: Float) {
        // A drag owns the primary button until the last finger lifts. Never
        // use a multi-touch centroid as the origin of the next drag segment.
        if (held && count > 1) return
        if (count > peak) {
            axis = 0
            pending = 0
            peak = count
            distance = 0f
        }
        startX = a
        startY = b
        x = a
        y = b
        rx = 0f
        ry = 0f
    }

    fun hold(count: Int) {
        if (!done && count == 3 && peak == 3 && distance < 12) {
            done = true
            out.settings()
        }
    }

    fun move(count: Int, a: Float, b: Float) {
        if (done || count != peak) return
        var dx = a - x
        val dy = b - y
        val sx = a - startX
        val sy = b - startY
        distance = max(distance, hypot(sx, sy))
        if (count == 3 && abs(sx) > 75 && abs(sx) > 1.6 * abs(sy)) {
            done = true
            out.swap(if (sx > 0) 1 else -1)
            return
        }
        if (count > 2 || distance < (if (count == 1) 4 else 7)) return
        if (count == 2 && navigation) {
            if (axis == 0) {
                if (distance < 12) return
                axis = if (abs(sx) > 1.8f * abs(sy)) 1 else 2
            }
            if (axis == 1) {
                if (pending == 0 && abs(sx) >= 72 && abs(sx) > 1.8f * abs(sy))
                    pending = if (sx < 0) 8 else 16
                return
            }
            dx = 0f
        }
        x = a
        y = b
        if (count == 1 && second && !held) {
            held = true
            out.report(1, 0, 0, 0, 0)
        }
        val gain =
            if (count == 1)
                speed *
                    (if (acceleration) min(2.25, 0.74 + hypot(dx.toDouble(), dy.toDouble()) / 25)
                    else 1.0)
            else (scroll * (if (reverse) -1 else 1) / 16).toDouble()
        rx = (rx + dx * gain).toFloat()
        ry = (ry + dy * gain).toFloat()
        var ix = rx.toInt()
        var iy = ry.toInt()
        rx -= ix
        ry -= iy
        while (ix != 0 || iy != 0) {
            val u = ix.coerceIn(-127, 127)
            val v = iy.coerceIn(-127, 127)
            if (count == 1) out.report(if (held) 1 else 0, u, v, 0, 0)
            else out.report(0, 0, 0, -v, u)
            ix -= u
            iy -= v
        }
    }

    fun end(now: Long) {
        if (!done && peak == 2 && pending != 0) {
            out.report(pending, 0, 0, 0, 0)
            out.report(0, 0, 0, 0, 0)
        } else if (
            !done && !held && peak <= 3 && distance < (if (peak == 1) 4 else 7) && now - start < 300
        ) {
            out.report(1 shl (peak - 1), 0, 0, 0, 0)
            out.report(0, 0, 0, 0, 0)
            if (peak == 1 && !second) {
                lastTap = now
                lastX = x
                lastY = y
            }
        }
        release()
        done = true
    }

    private fun release() {
        if (held) out.report(0, 0, 0, 0, 0)
        held = false
    }

    fun cancel() {
        release()
        lastTap = -1000
        done = true
    }
}
