package com.slpixe.glide

import android.os.Handler
import android.os.Looper
import java.net.Inet4Address

/** Foreground-only. Every asynchronous callback is conditional on the selected link. */
internal class WifiSession(private val pad: Pad) : WifiLink.Events {
    private val main = Handler(Looper.getMainLooper())
    private var link: WifiLink? = null
    private var browse: Receivers? = null
    private var target = ""
    private var retrying = false
    private var attempts = 0
    var online = false
        private set

    val busy get() = target.isNotEmpty()

    fun stop() {
        main.removeCallbacksAndMessages(null)
        browse?.close()
        browse = null
        val previous = link
        link = null
        online = false
        target = ""
        retrying = false
        attempts = 0
        previous?.close()
    }

    private fun selected() = target.isNotEmpty() && target == pad.address(pad.slot)

    fun connect() {
        if (busy) return
        target = pad.address(pad.slot)
        dial()
    }

    private fun dial() {
        if (!selected()) return stop()
        if (!pad.lanAllowed()) return finish("Allow Local network to connect to this Mac.")
        val saved = WifiLink.address(pad.prefs.getString("ip:$target", "").orEmpty())
        pad.say(if (retrying) "Reconnecting…" else "Connecting to " + pad.name(pad.slot) + "…")
        if (saved != null && WifiLink.tunnel(saved)) {
            val vpn = Lan.route(pad, saved)
                ?: return unavailable("Connect Tailscale on this phone, then try again.")
            return open(vpn, saved)
        }
        val lan = Lan.current(pad) ?: return unavailable("Connect to the same Wi-Fi as your Mac.")
        if (saved != null && lan.accepts(saved)) open(lan, saved)
        else locate(lan, null, WifiLink.Failure.NETWORK)
    }

    // A DHCP change should not require another pairing. Browse briefly only
    // after the cached endpoint failed, then verify the full pin before auth.
    private fun locate(lan: Lan, previous: Inet4Address?, reason: WifiLink.Failure) {
        val expected = "Glide " + target.removePrefix("wifi:").take(10)
        val lookup = Receivers(pad, lan) { label, address ->
            if (browse != null && selected() && label.substringBefore(" (") == expected &&
                address != null && address != previous
            ) {
                browse?.close()
                browse = null
                open(lan, address, relocated = true)
            }
        }
        browse = lookup
        lookup.start()
        main.postDelayed({
            if (browse === lookup) {
                lookup.close()
                browse = null
                if (reason == WifiLink.Failure.IDENTITY) finish(reason.hint)
                else unavailable(reason.hint)
            }
        }, 3200)
    }

    private var relocated = false

    private fun open(lan: Lan, address: Inet4Address, relocated: Boolean = false) {
        val id = target
        this.relocated = relocated
        val next = WifiLink(address, lan::socket, this) { WifiStore.open(pad.prefs, id) }
        link = next
        next.start()
    }

    override fun connected(link: WifiLink) {
        main.post {
            if (link !== this.link || !selected()) return@post
            retrying = false
            attempts = 0
            online = true
            if (relocated) pad.prefs.edit().putString("ip:$target", link.host.hostAddress).apply()
            pad.wifiConfirmed()
        }
    }

    override fun failed(link: WifiLink, reason: WifiLink.Failure) {
        main.post {
            if (link !== this.link || !selected()) return@post
            this.link = null
            val wasOnline = online
            online = false
            if (wasOnline) {
                retrying = pad.prefs.getBoolean("reconnect", true)
                pad.motion.cancel()
            }
            if (!wasOnline && !relocated && !WifiLink.tunnel(link.host) && pad.lanAllowed() &&
                (reason == WifiLink.Failure.NETWORK || reason == WifiLink.Failure.IDENTITY)) {
                val lan = Lan.current(pad)
                if (lan != null) return@post locate(lan, link.host, reason)
            }
            if (reason == WifiLink.Failure.DROPPED || reason == WifiLink.Failure.NETWORK) {
                val hint = if (WifiLink.tunnel(link.host))
                    "Open Tailscale and Glide Receiver on the Mac, then tap Connect."
                else reason.hint
                unavailable(hint)
            } else finish(reason.hint)
        }
    }

    private fun unavailable(message: String) {
        if (!retrying || attempts >= 3 || !pad.prefs.getBoolean("reconnect", true))
            return finish(message)
        pad.say("Wi-Fi lost · reconnecting…")
        val delay = when (attempts++) { 0 -> 1000L; 1 -> 4000L; else -> 10000L }
        main.postDelayed({ dial() }, delay)
    }

    fun disableReconnect() {
        if (retrying) finish("Disconnected · choose Connect to resume")
    }

    private fun finish(message: String) {
        stop()
        pad.say(message)
    }

    fun report(buttons: Int, x: Int, y: Int, wheel: Int, pan: Int) =
        online && link?.offer(buttons, x, y, wheel, pan) == true
}
