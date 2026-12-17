package com.slpixe.glide

import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.*
import android.text.TextUtils
import android.view.*
import android.widget.*
import android.widget.LinearLayout.LayoutParams as LP
import java.util.Locale
import kotlin.math.roundToInt

private val WHITE = 0xffeffaff.toInt()
private val MUTED = 0xffb6b5db.toInt()
private val BG = 0xff09091b.toInt()
private val CARD = 0xff171634.toInt()
private val RED = 0xffff779e.toInt()

internal class Controls(private val a: Pad) : FrameLayout(a) {
    private val scroll = ScrollView(a)
    private val body = LinearLayout(a)
    private val skyline = Skyline(a)
    private val tabs = mutableListOf<TextView>()
    private var activeTab = -1
    private var hadLights = false
    private var hadOverride = false
    private var guide = false
    private var reordering = false
    private var expanded = -1
    private var picker = -1
    private var wifiSetup: WifiSetup? = null
    private var deleting = -1
    private var editing = -1
    private var draft = 0
    private var previousY = 0
    private var accent = a.color(a.slot)
    private val frame = shape(BG, 25)

    private fun d(n: Int) = a.dp(n)

    private fun shape(c: Int, r: Int) =
        GradientDrawable().apply {
            setColor(c)
            cornerRadius = d(r).toFloat()
        }

    private fun tint(c: Int) =
        Color.rgb(15 + Color.red(c) / 10, 18 + Color.green(c) / 10, 22 + Color.blue(c) / 10)

    private fun click(v: View, task: () -> Unit) {
        v.setOnClickListener { task() }
        v.isFocusable = true
        v.foreground = RippleDrawable(ColorStateList.valueOf(0x32ffffff), null, shape(WHITE, 14))
    }

    private fun block(
        parent: LinearLayout,
        horizontal: Boolean = false,
        top: Int = 0,
        bg: Int = 0,
        pad: Int = 0,
    ): LinearLayout {
        val row = LinearLayout(a)
        row.orientation = if (horizontal) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(d(pad), d(pad), d(pad), d(pad))
        parent.addView(row, LP(-1, -2).apply { topMargin = d(top) })
        if (bg != 0) row.background = Panel(a, bg, 0xff4a427c.toInt(), false)
        return row
    }

    private fun text(
        parent: LinearLayout,
        label: String,
        size: Int,
        color: Int = WHITE,
        strong: Boolean = false,
    ): TextView {
        val v = TextView(a)
        v.text = label
        v.textSize = size.toFloat()
        v.setTextColor(color)
        v.typeface = Typeface.create(if (strong) "sans-serif-medium" else "sans-serif", 0)
        v.gravity = Gravity.CENTER_VERTICAL
        parent.addView(v, LP(-2, -2))
        return v
    }

    private fun grow(v: View) {
        (v.layoutParams as LP).apply {
            width = 0
            weight = 1f
        }
    }

    private fun action(
        parent: LinearLayout,
        label: String,
        color: Int,
        bg: Int = 0,
        task: () -> Unit,
    ): TextView {
        val v = text(parent, label, 15, color, true)
        v.gravity = Gravity.CENTER
        v.minHeight = d(46)
        v.setPadding(d(13), d(6), d(13), d(6))
        if (bg != 0) v.background = shape(bg, 6)
        click(v, task)
        return v
    }

    private fun wide(v: View) {
        v.layoutParams.width = -1
    }

    private fun section(title: String) {
        val row = block(body, true, 11)
        text(row, "/// ", 16, PINK, true).letterSpacing = .05f
        text(row, title, 13, WHITE, true).letterSpacing = .15f
        val rule = View(a)
        rule.background =
            GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xff7342a0.toInt(), 0xff291e51.toInt()),
            )
        row.addView(rule, LP(0, d(1), 1f).apply { leftMargin = d(10) })
    }

    private fun buildHeader(header: LinearLayout) {
        val top = FrameLayout(a)
        header.addView(top, LP(-1, d(82)))
        top.addView(skyline)
        val done = TextView(a)
        done.text = "DONE"
        done.setTextColor(ICE)
        done.gravity = Gravity.CENTER
        done.textSize = 13f
        done.letterSpacing = .1f
        done.typeface = Typeface.create("sans-serif-medium", 0)
        done.background = Panel(a, 0xdb092337.toInt(), ICE, true)
        click(done, a::closeSettings)
        top.addView(done, LayoutParams(d(74), d(48), Gravity.END or Gravity.CENTER_VERTICAL))
        val row = block(header, true, 3)
        for (i in 0..1) {
            val t = action(row, if (i == 1) "GESTURES" else "SETTINGS", MUTED) { tab(i == 1) }
            t.textSize = 13f
            t.letterSpacing = .14f
            grow(t)
            if (i == 1) (t.layoutParams as LP).leftMargin = d(6)
            tabs.add(t)
        }
    }

    private fun updateHeader(lights: Boolean, force: Boolean) {
        val target = if (guide) 1 else 0
        if (target == activeTab && lights == hadLights && force == hadOverride) return
        activeTab = target
        hadLights = lights
        hadOverride = force
        tabs.forEachIndexed { i, t ->
            val active = i == target
            val hue = if (i == 1) PINK else ICE
            t.setTextColor(if (active) hue else MUTED)
            val tile =
                Panel(
                    a,
                    if (active) tint(hue) else CARD,
                    if (active) hue else 0xff443872.toInt(),
                    active,
                )
            t.background = tile
            if (active) skyline.tab = tile
        }
        skyline.animateLights(lights, force)
    }

    private fun setBorder(hue: Int) {
        frame.setStroke(if (a.connected() && a.prefs.getBoolean("border", true)) d(3) else 0, hue)
    }

    fun refresh() {
        accent = a.color(a.slot)
        setBorder(accent)
        body.removeAllViews()
        val lights = a.prefs.getBoolean("lights", true)
        val force = a.prefs.getBoolean("forceLights", false)
        updateHeader(lights, force)
        if (guide) return gestures()
        if (editing >= 0) {
            ColourEditor()
            return
        }
        if (picker >= 0) return devices()
        if (!a.connected()) {
            text(body, a.message, 14, MUTED).setPadding(d(4), d(14), 0, 0)
            if (!a.isWifi() && !a.ready) wide(action(body, "Check Bluetooth", accent, task = a::recover))
        }
        section(if (reordering) "ORDER & COLOUR" else "DEVICES")
        for (i in 0 until a.count) slot(i)
        if (reordering) {
            text(
                    body,
                    if (a.count > 1)
                        "Tap a device to change its colour. The arrows save the new order immediately."
                    else "Tap the device to change its colour.",
                    14,
                    MUTED,
                )
                .setPadding(d(4), d(10), d(4), d(6))
            wide(
                action(body, "Back to devices", ICE) {
                    reordering = false
                    refresh()
                }
            )
        } else {
            val tools = block(body, true, 1)
            grow(
                action(tools, "＋  Add slot", accent) {
                    a.addSlot()
                    expanded = a.count - 1
                    deleting = -1
                    refresh()
                }
            )
            grow(
                action(tools, "Order & colour", ICE) {
                    expanded = -1
                    deleting = -1
                    reordering = true
                    refresh()
                }
            )
        }
        section("MOTION")
        val card = block(body, false, 6, CARD, 16)
        text(
            card,
            if (a.sync()) "All devices"
            else "Slot " + Slots.letter(a.slot) + "   ·   " + a.name(a.slot),
            16,
            accent,
            true,
        )
        slider(card, true)
        slider(card, false)
        toggle(card, "Sync speeds across devices", "sync", false)
        text(
            card,
            if (a.sync()) "Turn off to restore individual speeds."
            else "Starts with the selected slot’s speeds.",
            13,
            MUTED,
        )
        orientationPicker()
        section("PREFERENCES")
        val opts = block(body, false, 6, CARD, 14)
        toggle(opts, "Pointer acceleration", "acceleration", true)
        toggle(opts, "Two-finger navigation", "navigation", true)
        text(
            opts,
            "Swipe left for Back or right for Forward. Turn off for horizontal scrolling.",
            13,
            MUTED,
        )
        toggle(opts, "Reverse scrolling", "reverse", false)
        toggle(opts, "Reconnect after a drop", "reconnect", true)
        toggle(opts, "Connection buzzes", "buzz", true)
        toggle(opts, "Coloured border", "border", true)
        toggle(opts, "Ambient lights in Settings", "lights", true)
        if (lights && (force || !android.animation.ValueAnimator.areAnimatorsEnabled())) {
            text(
                opts,
                if (force) "Only these lights can run with Android animations off."
                else "Android has paused the lights because animations are off.",
                13,
                MUTED,
            )
            toggle(opts, "Allow lights with reduced motion", "forceLights", false)
        }
        toggle(opts, "Fade after 15 seconds", "fade", false)
        text(
            opts,
            "Hides the border, label and dots until you touch the pad. The screen stays awake.",
            13,
            MUTED,
        )
        section("DIAGNOSTICS")
        val test = block(body, false, 6, CARD, 14)
        if (a.lastTrial.isNotEmpty()) text(test, a.lastTrial, 14, ICE)
        text(
            test,
            "Use the pad, then reopen Settings for results. Timing ends at Bluetooth submission or the Wi-Fi queue. " +
                "For battery use, stay unplugged for at least 10 minutes.",
            13,
            MUTED,
        )
        wide(action(test, "Start trackpad test", accent, task = a::startTrial))
    }

    private fun editColour(i: Int) {
        editing = i
        draft = a.color(i)
        previousY = scroll.scrollY
        refresh()
        scroll.scrollTo(0, 0)
    }

    private fun finishColour(save: Boolean) {
        if (save) a.prefs.edit().putInt("color$editing", draft).apply()
        editing = -1
        refresh()
        scroll.post { scroll.scrollTo(0, previousY) }
    }

    private val swatches =
        intArrayOf(
            0xff56e5ca.toInt(),
            ICE,
            0xff9abfff.toInt(),
            0xffbfabff.toInt(),
            PINK,
            0xffef97bc.toInt(),
            0xffff737c.toInt(),
            0xffffb354.toInt(),
            0xffffe45b.toInt(),
            0xffcdf480.toInt(),
            0xff50ff91.toInt(),
            0xfff4f7ff.toInt(),
        )
    private val names =
        arrayOf(
            "Teal",
            "Cyan",
            "Blue",
            "Violet",
            "Magenta",
            "Rose",
            "Coral",
            "Amber",
            "Yellow",
            "Lime",
            "Green",
            "Ice white",
        )

    private inner class ColourEditor {
        val hsv = FloatArray(3)
        val chips = mutableListOf<TextView>()
        val preview: LinearLayout
        val badge: TextView
        val hex: TextView
        val save: TextView
        val hue: Spectrum
        val saturation: Spectrum

        init {
            section("SLOT COLOUR")
            preview = block(body, true, 6, 0, 15)
            badge = text(preview, Slots.letter(editing), 18, WHITE, true)
            badge.gravity = Gravity.CENTER
            badge.setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            badge.layoutParams = LP(d(42), d(42))
            val name = text(preview, a.name(editing), 17, WHITE, true)
            grow(name)
            name.setPadding(d(12), 0, d(4), 0)
            name.setSingleLine()
            name.ellipsize = TextUtils.TruncateAt.END
            hex = text(preview, "", 14, WHITE, true)
            hex.typeface = Typeface.MONOSPACE
            section("PRESETS")
            for (start in swatches.indices step 6) {
                val row = block(body, true, 5)
                for (i in start until start + 6) {
                    val chip = text(row, "", 18, BG, true)
                    chips.add(chip)
                    chip.contentDescription = names[i]
                    chip.gravity = Gravity.CENTER
                    chip.layoutParams = LP(0, d(48), 1f).apply { if (i % 6 != 0) leftMargin = d(7) }
                    chip.background = shape(swatches[i], 8)
                    click(chip) {
                        draft = swatches[i]
                        syncHue()
                    }
                }
            }
            section("CUSTOM")
            val box = block(body, false, 6, CARD, 14)
            hue = bar(box, "Hue", true)
            saturation = bar(box, "Saturation", false)
            val buttons = block(body, true, 14)
            val cancel = action(buttons, "Cancel", MUTED) { finishColour(false) }
            cancel.background = Panel(a, CARD, MUTED, false)
            grow(cancel)
            save = action(buttons, "Save colour", ICE) { finishColour(true) }
            grow(save)
            (save.layoutParams as LP).leftMargin = d(10)
            syncHue()
        }

        fun syncHue() {
            Color.colorToHSV(draft, hsv)
            val limit = FloatArray(3)
            Color.colorToHSV(bright(hsv[0], 1f), limit)
            hsv[1] = minOf(1f, hsv[1] / limit[1])
            hue.progress = hsv[0].roundToInt()
            saturation.progress = (hsv[1] * 100).roundToInt()
            paint()
        }

        fun bar(box: LinearLayout, title: String, rainbow: Boolean): Spectrum {
            text(box, title, 15)
            val bar = Spectrum(rainbow)
            bar.contentDescription = title
            box.addView(bar, LP(-1, d(54)))
            bar.changes { value ->
                if (rainbow) hsv[0] = value.toFloat() else hsv[1] = value / 100f
                draft = bright(hsv[0], hsv[1])
                paint()
            }
            return bar
        }

        fun bright(angle: Float, amount: Float): Int {
            val v = floatArrayOf(angle, 1f, 1f)
            while (Color.luminance(Color.HSVToColor(v)) < .34f && v[1] > .01f) v[1] -= .01f
            v[1] *= amount
            return Color.HSVToColor(v)
        }

        fun paint() {
            preview.background = Panel(a, tint(draft), draft, true)
            badge.background = Panel(a, BG, draft, true)
            badge.setTextColor(draft)
            hex.text = String.format(Locale.ROOT, "#%06X", draft and 0xffffff)
            hex.setTextColor(draft)
            chips.forEachIndexed { i, chip ->
                chip.isSelected = draft == swatches[i]
                chip.text = if (chip.isSelected) "✓" else ""
            }
            save.background = Panel(a, tint(draft), draft, true)
            save.setTextColor(draft)
            hue.invalidate()
            saturation.invalidate()
            if (editing == a.slot) setBorder(draft)
        }

        inner class Spectrum(val rainbow: Boolean) : SeekBar(a) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)

            init {
                max = if (rainbow) 360 else 100
                setPadding(d(12), 0, d(12), 0)
                thumb = null
                background = null
                progressDrawable = null
            }

            override fun onDraw(c: Canvas) {
                val left = paddingLeft.toFloat()
                val right = (width - paddingRight).toFloat()
                val cy = height / 2f
                if (right <= left) return
                val colours =
                    if (rainbow) IntArray(7) { bright(it * 60f, 1f) }
                    else intArrayOf(Color.WHITE, bright(hsv[0], 1f))
                p.shader = LinearGradient(left, 0f, right, 0f, colours, null, Shader.TileMode.CLAMP)
                c.drawRoundRect(
                    left - d(6),
                    cy - d(7),
                    right + d(6),
                    cy + d(7),
                    d(5).toFloat(),
                    d(5).toFloat(),
                    p,
                )
                p.shader = null
                val cx = left + (right - left) * progress / max
                p.color = WHITE
                c.drawCircle(cx, cy, d(12).toFloat(), p)
                p.color = BG
                c.drawCircle(cx, cy, d(10).toFloat(), p)
                p.color = draft
                c.drawCircle(cx, cy, d(7).toFloat(), p)
            }
        }
    }

    private fun slotAction(row: LinearLayout, label: String, hue: Int, task: () -> Unit) {
        val button = text(row, label.uppercase(Locale.ROOT), 12, hue, true)
        button.gravity = Gravity.CENTER
        button.minHeight = d(60)
        button.letterSpacing = .055f
        button.setPadding(d(3), d(8), d(3), d(7))
        button.contentDescription = label
        button.background = Panel(a, tint(hue), hue, true)
        button.setCompoundDrawables(null, Glyph(label, hue, d(20)), null, null)
        button.compoundDrawablePadding = d(4)
        grow(button)
        val lp = button.layoutParams as LP
        if (row.childCount > 1) lp.leftMargin = d(6)
        if (label == "Disconnect") lp.weight = 1.16f
        click(button, task)
        button.foreground =
            RippleDrawable(
                ColorStateList.valueOf(alpha(hue, 64)),
                null,
                Panel(a, WHITE, WHITE, false),
            )
    }

    private fun arrow(row: LinearLayout, i: Int, step: Int) {
        val to = i + step
        val available = to in 0 until a.count
        val hue = if (available) ICE else 0xff615e7e.toInt()
        val b =
            action(row, if (step < 0) "↑" else "↓", hue) {
                a.moveSlot(i, to)
                refresh()
                body.accessibilityPaneTitle = "Moved to slot " + Slots.letter(to)
            }
        b.isEnabled = available
        b.textSize = 23f
        b.setPadding(0, 0, 0, 0)
        b.contentDescription = "Move " + a.name(i) + (if (step < 0) " up" else " down")
        b.background = Panel(a, BG, hue, false)
        b.layoutParams = LP(d(48), d(48)).apply { leftMargin = d(6) }
    }

    private fun slot(i: Int) {
        val c = a.color(i)
        val selected = i == a.slot
        val empty = a.address(i).isEmpty()
        val box = block(body, false, 7, 0, 4)
        box.background = Panel(a, tint(c), if (selected) c else alpha(c, 112), selected)
        val row = block(box, true, 0, 0, 10)
        row.minimumHeight = d(62)
        val badge = text(row, Slots.letter(i), 16, c, true)
        badge.gravity = Gravity.CENTER
        badge.setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
        badge.background = Panel(a, BG, c, true)
        badge.layoutParams = LP(d(36), d(36))
        val info = block(row)
        grow(info)
        info.setPadding(d(12), 0, d(6), 0)
        val name = a.name(i)
        val kind = if (empty) "" else a.routeName(i)
        val title = text(info, name, 17, WHITE, true)
        title.setSingleLine()
        title.ellipsize = TextUtils.TruncateAt.END
        if (!empty) {
            val route = text(info, kind, 13, MUTED, true)
            route.setCompoundDrawables(Glyph(kind, c, d(16)), null, null, null)
            route.compoundDrawablePadding = d(5)
            route.setSingleLine()
            route.ellipsize = TextUtils.TruncateAt.END
        }
        val description = "Slot " + Slots.letter(i) + ", " + name + if (empty) "" else ", " + kind
        if (reordering) {
            click(row) { editColour(i) }
            row.contentDescription = "Change colour for $description"
            val colour = text(row, "COLOUR", 11, c, true)
            colour.gravity = Gravity.CENTER
            colour.letterSpacing = .07f
            colour.background = Panel(a, BG, c, true)
            colour.setCompoundDrawables(null, Glyph("Colour", c, d(18)), null, null)
            colour.compoundDrawablePadding = d(2)
            colour.minWidth = d(72)
            colour.minHeight = d(48)
            colour.setPadding(d(8), d(5), d(8), d(5))
            if (a.count > 1) {
                arrow(row, i, -1)
                arrow(row, i, 1)
            }
            return
        }
        val status =
            when {
                empty -> "Assign"
                !selected -> ""
                a.connected() -> "●  Connected"
                a.wifiBusy() -> "Connecting"
                else -> "Selected"
            }
        if (status.isNotEmpty()) text(row, status, 13, c, true)
        row.contentDescription = description + if (status.isEmpty()) "" else ", " + status.removePrefix("●  ")
        row.stateDescription = if (expanded == i) "Expanded" else "Collapsed"
        text(row, if (expanded == i) "  −" else "  ›", 22, MUTED)
        click(row) {
            expanded = if (expanded == i) -1 else i
            deleting = -1
            refresh()
        }
        if (expanded != i) return
        if (deleting == i) {
            val detail = if (a.isWifi(i))
                "Remove this slot and its Wi-Fi key? Use Forget phone on the Mac to revoke access."
                else "Remove this slot? Bluetooth pairing stays saved. Later slots move up."
            text(box, detail, 14)
                .setPadding(d(12), d(8), d(12), d(8))
            val actions = block(box, true, 0, 0, 3)
            slotAction(actions, "Cancel", ICE) {
                deleting = -1
                refresh()
            }
            slotAction(actions, "Remove", RED) {
                expanded = -1
                deleting = -1
                a.removeSlot(i)
                refresh()
            }
            return
        }
        val actions = block(box, true, 0, 0, 5)
        if (selected && (a.connected() || a.wifiBusy())) slotAction(actions, "Disconnect", c, a::disconnect)
        else if (!empty)
            slotAction(actions, "Connect", c) {
                expanded = -1
                a.choose(i, a.address(i))
            }
        slotAction(actions, if (empty) "Assign" else "Reassign", 0xffc0a0ff.toInt()) {
            picker = i
            refresh()
            scroll.scrollTo(0, 0)
        }
        slotAction(actions, "Remove", 0xffff7198.toInt()) {
            deleting = i
            refresh()
        }
    }

    fun showWifi(i: Int) {
        if (picker != i || guide || wifiSetup != null) return
        val setup = WifiSetup(a, i) {
            picker = -1
            expanded = -1
            scroll.scrollTo(0, 0)
        }
        wifiSetup = setup
        setup.setOnDismissListener { if (wifiSetup === setup) wifiSetup = null }
        setup.show()
    }

    fun stopWifiSetup() {
        wifiSetup?.dismiss()
        wifiSetup = null
    }

    fun wifiDenied() {
        Toast.makeText(a, "Allow Local network in App info to use Wi-Fi.", Toast.LENGTH_LONG).show()
    }

    private fun devices() {
        wide(action(body, "‹  Back to devices", accent, task = ::back))
        section("ASSIGN SLOT " + Slots.letter(picker))
        val wifi = action(body, "Wi-Fi Mac", ICE) { a.setupWifi(picker) }
        wifi.background = Panel(a, tint(ICE), ICE, true)
        wide(wifi)
        (wifi.layoutParams as LP).topMargin = d(10)
        text(body, "Use Glide Receiver over local Wi-Fi or Tailscale.", 13, MUTED)
            .setPadding(d(4), d(8), 0, d(6))
        section("BLUETOOTH")
        if (!a.allowed() || a.adapter?.isEnabled != true) {
            text(body, "Allow Nearby devices and turn on Bluetooth to see paired computers.", 15, MUTED)
            wide(action(body, "Check Bluetooth", accent, CARD, a::recover))
            return
        }
        val pair = action(body, "Pair a new device", accent, task = a::pair)
        pair.background = Panel(a, tint(accent), accent, true)
        (pair.layoutParams as LP).topMargin = d(10)
        wide(pair)
        if (a.pairing) {
            text(body, a.message, 15)
            wide(action(body, "Refresh paired devices", accent, CARD, ::refresh))
        }
        for (device in a.adapter?.bondedDevices.orEmpty()) {
            val mac = device.address
            val owner = (0 until a.count).firstOrNull { mac == a.address(it) }
            val row = block(body, false, 8, CARD, 15)
            text(row, device.name ?: "Bluetooth device", 17, WHITE, true)
            text(
                row,
                (if (owner == null) "Paired" else "Slot " + Slots.letter(owner)) +
                    "   ·   " +
                    mac.takeLast(5),
                13,
                MUTED,
            )
            if (owner == null || owner == picker)
                click(row) {
                    val target = picker
                    picker = -1
                    expanded = -1
                    a.choose(target, mac)
                    scroll.scrollTo(0, 0)
                }
        }
    }

    fun back() {
        when {
            guide -> tab(false)
            editing >= 0 -> finishColour(false)
            picker >= 0 -> {
                picker = -1
                if (a.pairing) {
                    a.pairing = false
                    a.connect()
                }
                refresh()
            }
            reordering -> {
                reordering = false
                refresh()
            }
            expanded >= 0 -> {
                expanded = -1
                deleting = -1
                refresh()
            }
            else -> a.closeSettings()
        }
    }

    private fun tab(g: Boolean) {
        guide = g
        refresh()
        scroll.scrollTo(0, 0)
        body.alpha = .5f
        body.translationX = d(if (g) 12 else -12).toFloat()
        body.animate().alpha(1f).translationX(0f).setDuration(170).start()
    }

    private fun SeekBar.changes(change: (Int) -> Unit) {
        setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onStartTrackingTouch(bar: SeekBar) {}

                override fun onStopTrackingTouch(bar: SeekBar) {}

                override fun onProgressChanged(bar: SeekBar, value: Int, user: Boolean) {
                    if (user) change(value)
                }
            }
        )
    }

    private fun slider(box: LinearLayout, pointer: Boolean) {
        val labels = block(box, true, 14)
        val title = if (pointer) "Pointer speed" else "Scroll speed"
        grow(text(labels, title, 16))
        val hue = if (pointer) ICE else PINK
        val speed = if (pointer) a.motion.speed else a.motion.scroll
        val value = text(labels, speed.toString() + "×", 17, hue, true)
        value.setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
        val bar = Meter(a, hue)
        bar.contentDescription = title
        bar.max = if (pointer) 48 else 28
        box.addView(bar, LP(-1, d(50)))
        bar.progress = (10 * speed).roundToInt() - 2
        bar.changes { n ->
            bar.invalidate()
            val f = (n + 2) / 10f
            value.text = f.toString() + "×"
            if (pointer) a.motion.speed = f else a.motion.scroll = f
            val key =
                if (a.sync()) {
                    if (pointer) "sharedPointer" else "sharedScroll"
                } else (if (pointer) "speed" else "scroll") + a.slot
            a.prefs.edit().putFloat(key, f).apply()
        }
    }

    private fun orientationPicker() {
        section("APP ORIENTATION")
        val card = block(body, false, 6, CARD, 12)
        val row = block(card, true)
        val hint = text(card, "", 13, MUTED)
        hint.setPadding(d(2), d(9), d(2), 0)
        val choices = intArrayOf(PadOrientation.SYSTEM, 0, 90, 180, 270)
        fun select(degrees: Int) {
            for (i in choices.indices) {
                val button = row.getChildAt(i) as TextView
                val selected = degrees == choices[i]
                button.isSelected = selected
                button.setTextColor(if (selected) accent else WHITE)
                button.background =
                    if (selected) Panel(a, tint(accent), accent, true)
                    else Panel(a, BG, 0xff574676.toInt(), false)
            }
            hint.text = when (degrees) {
                0 -> "Portrait · top of phone up"
                90 -> "Landscape · top of phone on the left"
                180 -> "Portrait · top of phone down"
                270 -> "Landscape · top of phone on the right"
                else -> "Follow Android’s rotation setting. Pick an angle to override rotation lock in Glide."
            }
            if (degrees != PadOrientation.SYSTEM) hint.append("\nApplies to the trackpad and Settings.")
        }
        for ((i, degrees) in choices.withIndex()) {
            val label = if (degrees == PadOrientation.SYSTEM) "System" else "$degrees°"
            val button = text(row, label, 14, WHITE, true)
            button.gravity = Gravity.CENTER
            button.minHeight = d(48)
            button.contentDescription = "App orientation, $label"
            grow(button)
            if (i == 0) (button.layoutParams as LP).weight = 1.4f
            else (button.layoutParams as LP).leftMargin = d(4)
            click(button) {
                a.prefs.edit().putInt(PadOrientation.KEY, degrees).apply()
                select(degrees)
                a.applyOrientation()
            }
        }
        select(a.prefs.getInt(PadOrientation.KEY, PadOrientation.SYSTEM))
    }

    private fun toggle(box: LinearLayout, title: String, key: String, default: Boolean) {
        val enabled = a.prefs.getBoolean(key, default)
        val row = block(box, true)
        row.minimumHeight = d(52)
        val label = text(row, title, 15)
        grow(label)
        label.setPadding(0, d(6), d(8), d(6))
        val s = Switch(a)
        s.isChecked = enabled
        s.contentDescription = title
        s.showText = false
        s.splitTrack = false
        s.switchMinWidth = d(58)
        s.thumbTintList = null
        s.trackTintList = null
        fun update(on: Boolean) {
            s.trackDrawable = Rail(a, false, on, accent)
            s.thumbDrawable = Rail(a, true, on, accent)
        }
        update(enabled)
        s.setPadding(0, 0, 0, 0)
        s.minHeight = d(48)
        row.addView(s)
        label.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        row.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        s.setOnCheckedChangeListener { _, on ->
            if (key == "sync") a.setSync(on) else a.prefs.edit().putBoolean(key, on).apply()
            when (key) {
                "navigation" -> a.motion.navigation = on
                "reverse" -> a.motion.reverse = on
                "acceleration" -> a.motion.acceleration = on
                "reconnect" -> if (!on) a.disableReconnect()
                "border" -> setBorder(accent)
                "sync",
                "lights",
                "forceLights" -> {
                    refresh()
                    return@setOnCheckedChangeListener
                }
            }
            update(on)
        }
        click(row) { s.performClick() }
        row.isFocusable = false
    }

    private fun gestures() {
        group(
            "ONE FINGER",
            "Slide" to "Move pointer",
            "Tap" to "Left click",
            "Double tap" to "Double click",
            "Tap, then press and slide" to "Drag",
        )
        group(
            "TWO FINGERS",
            "During a drag, add a finger then lift the first" to "Continue dragging",
            "Slide up or down" to "Scroll",
            "Slide sideways" to
                (if (a.motion.navigation) "Left back · Right forward" else "Scroll horizontally"),
            "Tap" to "Right click",
        )
        group(
            "THREE FINGERS",
            "Tap" to "Middle click",
            "Swipe right" to "Next device",
            "Swipe left" to "Previous device",
            "Hold" to "Open settings",
        )
        section("SHORTCUT")
        text(
            body,
            "Tap the dots in the top-right corner to open Settings. Choose Order & colour to customise devices. Slot A buzzes once, B twice, C three times and so on.",
            15,
            MUTED,
        )
    }

    private fun group(title: String, vararg items: Pair<String, String>) {
        section(title)
        val box = block(body, false, 6, CARD, 12)
        for ((gesture, description) in items) {
            val row = block(box, true, 0, 0, 2)
            row.minimumHeight = d(44)
            grow(text(row, gesture, 15, WHITE, true))
            val value = text(row, description, 15, if (title.startsWith("TWO")) PINK else ICE)
            grow(value)
            value.gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
    }

    init {
        isClickable = true
        background = frame
        scroll.isVerticalScrollBarEnabled = false
        body.orientation = LinearLayout.VERTICAL
        val page = LinearLayout(a)
        page.orientation = LinearLayout.VERTICAL
        addView(page)
        val header = block(page)
        header.setPadding(d(18), d(24), d(18), d(8))
        body.setPadding(d(18), 0, d(18), d(28))
        scroll.addView(body)
        page.addView(scroll, LP(-1, 0, 1f))
        page.setPadding(0, 0, 0, d(16))
        buildHeader(header)
        refresh()
    }
}
