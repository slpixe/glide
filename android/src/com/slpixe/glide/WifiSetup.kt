package com.slpixe.glide

import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.text.InputFilter
import android.text.InputType
import android.text.method.DigitsKeyListener
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams as LP
import android.widget.ScrollView
import android.widget.TextView
import java.net.Inet4Address

/** The old slot is left untouched until both screens confirm the new receiver. */
internal class WifiSetup(
    private val pad: Pad,
    private val slot: Int,
    private val saved: () -> Unit,
) : Dialog(pad), WifiLink.Events {
    private val muted = 0xffb6b5db.toInt()
    private val bg = 0xff09091b.toInt()
    private val hue = pad.color(slot)
    private val scroll = ScrollView(pad)
    private val body = column()
    private var discovery: Receivers? = null
    private var pairing: WifiLink? = null
    private val nearby = mutableMapOf<String, Inet4Address>()
    private var draft = ""

    private fun d(value: Int) = pad.dp(value)

    private fun column() = LinearLayout(pad).apply { orientation = LinearLayout.VERTICAL }

    init {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setCanceledOnTouchOutside(false)
        body.setPadding(d(22), d(20), d(22), d(16))
        scroll.addView(body)
        scroll.background = Panel(pad, bg, hue, true)
        setContentView(scroll)
        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        @Suppress("DEPRECATION")
        window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }

    override fun onStart() {
        super.onStart()
        window?.setLayout(minOf(d(440), pad.resources.displayMetrics.widthPixels - d(32)), -2)
        search()
    }

    override fun onStop() {
        cleanup()
        super.onStop()
    }

    private fun cleanup() {
        discovery?.close()
        discovery = null
        pairing?.close()
        pairing = null
        nearby.clear()
    }

    private fun line(label: String, colour: Int = muted, size: Int = 15,
                     parent: LinearLayout = body): TextView {
        val view = TextView(pad)
        view.text = label
        view.textSize = size.toFloat()
        view.setTextColor(colour)
        parent.addView(view, LP(-1, -2).apply { topMargin = d(9) })
        return view
    }

    private fun button(label: String, colour: Int = ICE, parent: LinearLayout = body,
                       task: () -> Unit) {
        val view = line(label, colour, 15, parent)
        view.gravity = Gravity.CENTER
        view.typeface = Typeface.create("sans-serif-medium", 0)
        view.minHeight = d(48)
        view.setPadding(d(9), d(8), d(9), d(8))
        view.background = Panel(pad, bg, colour, true)
        view.isFocusable = true
        view.setOnClickListener { task() }
    }

    private fun header() {
        body.removeAllViews()
        scroll.scrollTo(0, 0)
        line("///  WI-FI    ·    SLOT " + Slots.letter(slot), hue, 14).apply {
            letterSpacing = .12f
            typeface = Typeface.MONOSPACE
        }
    }

    private fun search(error: String = "") {
        cleanup()
        header()
        if (error.isNotEmpty()) line(error, PINK).accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        line("Choose Pair phone in Glide Receiver. Select a nearby Mac or enter its Wi-Fi or Tailscale IP.")
        val lan = Lan.current(pad)
        if (lan == null) {
            line("No Wi-Fi for discovery. You can still enter a Tailscale address.", hue)
            button("Check again") { search() }
        } else {
            val list = column()
            body.addView(list, LP(-1, -2))
            fun draw() {
                list.removeAllViews()
                if (nearby.isEmpty()) line("Looking for receivers…", ICE, 14, list)
                for ((label, address) in nearby) {
                    button(label + "   ·   " + address.hostAddress, hue, list) { begin(address) }
                }
            }
            draw()
            val lookup = Receivers(pad, lan) { label, ip ->
                if (discovery != null && pairing == null) {
                    if (ip == null) nearby.remove(label) else nearby[label] = ip
                    draw()
                }
            }
            discovery = lookup
            lookup.start()
        }
        val field = EditText(pad)
        field.hint = "Wi-Fi or Tailscale IP"
        field.contentDescription = "Mac's Wi-Fi or Tailscale IPv4 address"
        field.setText(draft)
        field.setTextColor(Color.WHITE)
        field.setHintTextColor(muted)
        field.textSize = 16f
        field.setSingleLine()
        field.keyListener = DigitsKeyListener.getInstance("0123456789.")
        field.setRawInputType(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        field.imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        field.filters = arrayOf(InputFilter.LengthFilter(15))
        field.setPadding(d(12), d(8), d(12), d(8))
        field.background = Panel(pad, 0xff171634.toInt(), muted, false)
        body.addView(field, LP(-1, d(52)).apply { topMargin = d(14) })
        fun manual() {
            draft = field.text.toString()
            val host = WifiLink.address(draft)
            if (host != null) begin(host)
            else field.error = "Use the Wi-Fi or Tailscale IPv4 address shown by Glide Receiver."
        }
        field.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_GO) { manual(); true } else false
        }
        button("Pair by address", ICE) { manual() }
        button("Cancel", muted) { dismiss() }
    }

    private fun begin(host: Inet4Address) {
        val lan = Lan.route(pad, host) ?: return search(
            if (WifiLink.tunnel(host)) "Connect Tailscale on this phone and allow it in Glide Receiver."
            else "Choose a Mac on this Wi-Fi network or enter its Tailscale IP."
        )
        window?.insetsController?.hide(WindowInsets.Type.ime())
        cleanup()
        header()
        line("Contacting " + host.hostAddress + "…", ICE)
        button("Cancel", muted) { dismiss() }
        val link = WifiLink(host, lan::socket, this)
        pairing = link
        link.start()
    }

    override fun code(link: WifiLink, id: String, code: String) {
        pad.runOnUiThread {
            if (pairing !== link || !isShowing) return@runOnUiThread
            val owner = (0 until pad.count).firstOrNull { it != slot && pad.address(it) == id }
            if (owner != null)
                return@runOnUiThread search("This Mac is already in slot " + Slots.letter(owner) + ".")
            header()
            line("Compare this code with Glide Receiver on the Mac. Confirm only if both codes match.")
            line(code, ICE, 32).apply {
                typeface = Typeface.MONOSPACE
                gravity = Gravity.CENTER
                setPadding(0, d(14), 0, d(14))
            }
            button("Codes match", hue) {
                header()
                line(code, ICE, 25).apply { typeface = Typeface.MONOSPACE; gravity = Gravity.CENTER }
                line("Choose Allow phone on your Mac to finish pairing.")
                button("Cancel", muted) { dismiss() }
                link.confirm()
            }
            button("Cancel", PINK) { dismiss() }
        }
    }

    override fun paired(link: WifiLink, name: String, key: Credential) {
        val sealed = try { WifiStore.seal(key) } catch (_: Exception) {
            return failed(link, WifiLink.Failure.KEY)
        }
        pad.runOnUiThread {
            if (pairing !== link || !isShowing) return@runOnUiThread
            val id = key.id
            val edit = pad.prefs.edit().putString("secret:$id", sealed)
                .putString("name:$id", name).putString("ip:$id", link.host.hostAddress)
            dismiss()
            saved()
            pad.choose(slot, id, edit)
        }
    }

    override fun failed(link: WifiLink, reason: WifiLink.Failure) {
        pad.runOnUiThread { if (pairing === link && isShowing) search(reason.hint) }
    }
}
