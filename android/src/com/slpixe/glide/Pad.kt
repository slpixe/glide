package com.slpixe.glide

import android.Manifest.permission.BLUETOOTH_ADVERTISE
import android.Manifest.permission.BLUETOOTH_CONNECT
import android.app.Activity
import android.bluetooth.*
import android.bluetooth.BluetoothProfile.*
import android.content.*
import android.graphics.*
import android.os.*
import android.text.TextPaint
import android.text.TextUtils
import android.view.*
import android.widget.FrameLayout
import android.window.OnBackInvokedCallback
import kotlin.math.roundToInt

class Pad : Activity(), Motion.Output {
    companion object {
        // Five buttons, relative X/Y, wheel and Consumer AC Pan. No report ID.
        private val descriptor =
            byteArrayOf(
                0x05, 0x01, 0x09, 0x02, 0xA1.toByte(), 0x01,
                0x09, 0x01, 0xA1.toByte(), 0x00, 0x05, 0x09,
                0x19, 0x01, 0x29, 0x05, 0x15, 0x00,
                0x25, 0x01, 0x95.toByte(), 0x05, 0x75, 0x01,
                0x81.toByte(), 0x02, 0x95.toByte(), 0x01, 0x75, 0x03,
                0x81.toByte(), 0x03, 0x05, 0x01, 0x09, 0x30,
                0x09, 0x31, 0x09, 0x38, 0x15, 0x81.toByte(),
                0x25, 0x7F, 0x75, 0x08, 0x95.toByte(), 0x03,
                0x81.toByte(), 0x06, 0x05, 0x0C, 0x0A, 0x38,
                0x02, 0x95.toByte(), 0x01, 0x81.toByte(), 0x06, 0xC0.toByte(),
                0xC0.toByte(),
            )
        private val colors =
            intArrayOf(
                0xff56e5ca.toInt(),
                0xffffb354.toInt(),
                0xff9abfff.toInt(),
                0xffef97bc.toInt(),
                0xffbfabff.toInt(),
                0xffcdf480.toInt(),
            )
        private val permissions = arrayOf(BLUETOOTH_CONNECT, BLUETOOTH_ADVERTISE)
    }

    val motion = Motion(this)
    private val main = Handler(Looper.getMainLooper())
    private val packet = ByteArray(5)
    private val wifi = WifiSession(this)
    private var pairOnReady = false
    private var requestWifiFor = -1
    private lateinit var root: FrameLayout
    private lateinit var touch: Touch
    private var controls: Controls? = null
    lateinit var prefs: SharedPreferences
        private set

    var adapter: BluetoothAdapter? = null
        private set

    private var hid: BluetoothHidDevice? = null
    private var live: BluetoothDevice? = null
    var message = "Starting Bluetooth…"
        private set

    var count = 2
        private set

    var slot = 0
        private set

    var ready = false
        private set

    var pairing = false
    private var buttons = 0
    private var paused = false
    private var retry: Runnable? = null
    private var connectionCheck: Runnable? = null
    private var active = false
    private var service: MouseService? = null
    private var registering = false
    private var boot = true
    private var fadeEnabled = false
    private var faded = false
    private var fadeQueued = false
    private var lastActivity = 0L
    private val fade =
        object : Runnable {
            override fun run() {
                fadeQueued = false
                if (!connected() || controls != null || !fadeEnabled) return
                val remaining = 15000 - (SystemClock.uptimeMillis() - lastActivity)
                if (remaining > 0) fadeQueued = main.postDelayed(this, remaining)
                else {
                    faded = true
                    touch.invalidate()
                }
            }
        }

    private fun wake() {
        if (faded) {
            faded = false
            touch.invalidate()
        }
        if (controls != null || !fadeEnabled) return
        lastActivity = SystemClock.uptimeMillis()
        if (!fadeQueued)
            fadeQueued = main.postDelayed(fade, 15000)
    }

    fun dp(n: Int) = (n * resources.displayMetrics.density).roundToInt()

    fun address(i: Int) = prefs.getString("mac$i", "").orEmpty()

    fun isWifi(i: Int = slot) = address(i).startsWith("wifi:")

    fun routeName(i: Int): String {
        val id = address(i)
        if (!id.startsWith("wifi:")) return "Bluetooth"
        return if (prefs.getString("ip:$id", "")?.startsWith("100.") == true) "Tailscale" else "Wi-Fi"
    }

    fun lanAllowed() = Build.VERSION.SDK_INT < 37 ||
        checkSelfPermission(android.Manifest.permission.ACCESS_LOCAL_NETWORK) == 0

    fun setupWifi(i: Int) {
        if (lanAllowed()) controls?.showWifi(i)
        else {
            requestWifiFor = i
            requestPermissions(arrayOf(android.Manifest.permission.ACCESS_LOCAL_NETWORK), 2)
        }
    }

    fun color(i: Int) = prefs.getInt("color$i", colors[i % colors.size])

    fun addSlot() {
        val next =
            colors.firstOrNull { candidate -> (0 until count).none { color(it) == candidate } }
                ?: colors[count % colors.size]
        prefs.edit().putInt("color$count", next).putInt("count", count + 1).apply()
        count++
    }

    private fun SharedPreferences.Editor.copySlot(from: Int, to: Int) {
        putString("mac$to", address(from))
            .putInt("color$to", color(from))
            .putFloat("speed$to", prefs.getFloat("speed$from", 1.6f))
            .putFloat("scroll$to", prefs.getFloat("scroll$from", prefs.getFloat("scroll", 1f)))
    }

    fun moveSlot(from: Int, to: Int) {
        if (from !in 0 until count || to !in 0 until count || from == to) return
        val edit = prefs.edit()
        edit.copySlot(from, to)
        edit.copySlot(to, from)
        slot = Slots.afterSwap(slot, from, to)
        edit.putInt("slot", slot).apply()
        loadSpeed()
        touch.invalidate()
    }

    fun name(i: Int): String {
        val mac = address(i)
        if (mac.isEmpty()) return "Empty slot"
        if (mac.startsWith("wifi:")) return prefs.getString("name:$mac", "Mac") ?: "Mac"
        if (allowed()) {
            val device = adapter?.getRemoteDevice(mac)
            val label = device?.alias ?: device?.name
            if (!label.isNullOrBlank()) return label
        }
        return "Device " + Slots.letter(i)
    }

    fun sync() = prefs.getBoolean("sync", false)

    private fun loadSpeed() {
        motion.speed = prefs.getFloat(if (sync()) "sharedPointer" else "speed$slot", 1.6f)
        motion.scroll =
            prefs.getFloat(
                if (sync()) "sharedScroll" else "scroll$slot",
                prefs.getFloat("scroll", 1f),
            )
    }

    fun setSync(on: Boolean) {
        val edit = prefs.edit().putBoolean("sync", on)
        if (on) edit.putFloat("sharedPointer", motion.speed).putFloat("sharedScroll", motion.scroll)
        edit.apply()
        loadSpeed()
    }

    fun removeSlot(i: Int) {
        val current = i == slot
        if (current) {
            neutral()
            stopAttempts()
            wifi.stop()
        }
        val edit = prefs.edit()
        WifiStore.forget(edit, address(i))
        val last = count - 1
        for (j in i until last) edit.copySlot(j + 1, j)
        edit.remove("color$last").remove("mac$last").remove("speed$last").remove("scroll$last")
        count = maxOf(1, last)
        slot = minOf(count - 1, if (i < slot) slot - 1 else slot)
        edit.putInt("count", count).putInt("slot", slot).apply()
        loadSpeed()
        if (current) {
            live = null
            pairing = false
            say("Slot removed")
            if (address(slot).isNotEmpty() || ready) connect()
        } else controls?.refresh()
        touch.invalidate()
    }

    private fun matches(device: BluetoothDevice?) = device?.address == address(slot)

    fun connected() = wifi.online || (ready && matches(live))

    fun allowed() = permissions.all { checkSelfPermission(it) == 0 }

    private fun immerse() {
        window.insetsController?.apply {
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsets.Type.systemBars())
        }
    }

    override fun onWindowFocusChanged(focus: Boolean) {
        super.onWindowFocusChanged(focus)
        if (focus) immerse() else motion.cancel()
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        prefs = getSharedPreferences("glide", MODE_PRIVATE)
        applyOrientation()
        fadeEnabled = prefs.getBoolean("fade", false)
        paused = prefs.getBoolean("paused", false)
        slot = prefs.getInt("slot", 0)
        count = prefs.getInt("count", 2)
        loadSpeed()
        motion.navigation = prefs.getBoolean("navigation", true)
        motion.reverse = prefs.getBoolean("reverse", false)
        motion.acceleration = prefs.getBoolean("acceleration", true)
        adapter = getSystemService(BluetoothManager::class.java)?.adapter
        touch = Touch()
        root = FrameLayout(this)
        root.addView(touch)
        setContentView(root)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        immerse()
    }

    override fun onStart() {
        super.onStart()
        active = true
        if (boot && !isWifi() && adapter != null && !allowed()) requestPermissions(permissions, 1)
        boot = false
        if (paused || address(slot).isEmpty()) settings()
    }

    override fun onResume() {
        super.onResume()
        controls?.refresh()
        startMouse()
    }

    override fun onRequestPermissionsResult(
        request: Int,
        names: Array<out String>,
        result: IntArray,
    ) {
        super.onRequestPermissionsResult(request, names, result)
        if (request == 2) {
            val pending = requestWifiFor
            requestWifiFor = -1
            if (!lanAllowed()) {
                say("Allow Local network in App info to use Wi-Fi.")
                controls?.wifiDenied()
                return
            }
            if (pending in 0 until count) controls?.showWifi(pending)
        }
        controls?.refresh()
        startMouse()
    }

    private fun startMouse() {
        if (!active) return
        if (isWifi() && !pairing) {
            closeBluetooth()
            if (paused) return say("Disconnected · choose Connect to resume")
            wifi.connect()
            return
        }
        val bluetooth = adapter ?: return say("Bluetooth unavailable")
        if (!allowed()) return say("Allow Nearby devices, then retry")
        if (!bluetooth.isEnabled) return say("Turn Bluetooth on, then retry")
        val profile = hid
        if (profile == null && service == null) {
            say("Starting Bluetooth mouse…")
            val request = MouseService()
            service = request
            if (!bluetooth.getProfileProxy(this, request, HID_DEVICE)) {
                service = null
                say("Bluetooth HID device profile unavailable")
            } else
                main.postDelayed(
                    {
                        if (service === request && hid == null) {
                            service = null
                            say("No HID service response. Check phone support and retry.")
                        }
                    },
                    6000,
                )
        } else if (profile != null && !ready && !registering) {
            val info =
                BluetoothHidDeviceAppSdpSettings(
                    "Glide",
                    "Wireless mouse",
                    "Glide",
                    BluetoothHidDevice.SUBCLASS1_MOUSE,
                    descriptor,
                )
            val session = service ?: return
            registering = profile.registerApp(info, null, null, mainExecutor, callback(session))
            if (!registering) say("Mouse unavailable. Close other Bluetooth mouse apps and retry.")
            else
                main.postDelayed(
                    {
                        if (service === session && registering && !ready) {
                            registering = false
                            say("Mouse registration timed out. Retry.")
                        }
                    },
                    5000,
                )
        }
    }

    // Each bind has its own identity. A late callback from a previous foreground
    // session must never replace or disconnect the current profile.
    private inner class MouseService : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (service !== this || !active || (hid != null && hid !== proxy)) {
                if (hid !== proxy) adapter?.closeProfileProxy(profile, proxy)
                return
            }
            hid = proxy as BluetoothHidDevice
            startMouse()
        }

        override fun onServiceDisconnected(profile: Int) {
            if (service !== this) return
            service = null
            stopAttempts()
            registering = false
            ready = false
            hid = null
            live = null
            motion.cancel()
            say("Bluetooth stopped. Open Settings.")
        }
    }

    private fun neutral() {
        motion.cancel()
        if (connected()) report(0, 0, 0, 0, 0)
        buttons = 0
    }

    private fun closeBluetooth() {
        service = null
        pairOnReady = false
        hid?.let { profile ->
            if (allowed()) {
                live?.let { profile.disconnect(it) }
                if (ready || registering) profile.unregisterApp()
            }
            adapter?.closeProfileProxy(HID_DEVICE, profile)
        }
        ready = false
        registering = false
        live = null
        hid = null
    }

    override fun onStop() {
        active = false
        trial = null
        controls?.stopWifiSetup()
        stopAttempts()
        main.removeCallbacksAndMessages(null)
        fadeQueued = false
        if (wifi.online || allowed()) neutral() else motion.cancel()
        wifi.stop()
        closeBluetooth()
        super.onStop()
    }

    private fun callback(session: MouseService) =
        object : BluetoothHidDevice.Callback() {
            override fun onAppStatusChanged(device: BluetoothDevice?, ok: Boolean) {
                if (service !== session || hid == null || !active) return
                registering = false
                ready = ok
                if (!ok) {
                    stopAttempts()
                    live = null
                    motion.cancel()
                    return say("Mouse registration ended. Open Settings.")
                }
                if (pairOnReady && pairing) pair() else connect()
            }

            override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
                if (service !== session || !active || !ready) return
                if (paused && !pairing) {
                    if (state == STATE_CONNECTED) hid?.disconnect(device)
                    if (state == STATE_DISCONNECTED) say("Disconnected · choose Connect to resume")
                    return
                }
                when (state) {
                    STATE_CONNECTED ->
                        when {
                            pairing -> say("Paired? Tap a laptop’s Assign button.")
                            matches(device) -> confirm(device)
                            else -> hid?.disconnect(device)
                        }
                    STATE_DISCONNECTED -> {
                        val dropped = device == live
                        if (dropped) {
                            live = null
                            motion.cancel()
                            buttons = 0
                        }
                        if (connected()) return
                        if (pairing) say("Pair on the Mac, then assign a slot.")
                        else if (!matches(device)) connect()
                        else if (dropped) reconnectAfterDrop(device)
                        else if (retry == null) say("Disconnected · connect in Settings")
                    }
                }
            }

            override fun onGetReport(device: BluetoothDevice, type: Byte, id: Byte, size: Int) {
                val profile = hid ?: return
                if (service !== session || !ready) return
                if (type == BluetoothHidDevice.REPORT_TYPE_INPUT && id.toInt() == 0)
                    profile.replyReport(
                        device,
                        type,
                        id,
                        byteArrayOf(if (matches(device)) buttons.toByte() else 0, 0, 0, 0, 0),
                    )
                else profile.reportError(device, BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID)
            }
        }

    private fun stopAttempts() {
        retry?.let { main.removeCallbacks(it) }
        connectionCheck?.let { main.removeCallbacks(it) }
        retry = null
        connectionCheck = null
    }

    fun disableReconnect() {
        wifi.disableReconnect()
        if (retry == null) return
        stopAttempts()
        say("Disconnected · connect in Settings")
    }

    // Only a lost live connection starts this sequence. Failed attempts never
    // start their own sequence, and input is never buffered for replay.
    private fun reconnectAfterDrop(target: BluetoothDevice) {
        stopAttempts()
        if (!prefs.getBoolean("reconnect", true) || paused || pairing || !active || !ready)
            return say("Disconnected · connect in Settings")
        val profile = hid ?: return
        val delays = longArrayOf(1000, 4000, 10000)
        val task = object : Runnable {
            var attempt = 0

            override fun run() {
                if (retry !== this) return
                if (!active || !ready || paused || pairing || hid !== profile ||
                    !allowed() || adapter?.isEnabled != true || !matches(target) ||
                    target.bondState != BluetoothDevice.BOND_BONDED
                ) return disableReconnect()
                val state = profile.getConnectionState(target)
                if (state == STATE_CONNECTED) return confirm(target)
                if (attempt == delays.size) return disableReconnect()
                if (state == STATE_DISCONNECTED) profile.connect(target)
                attempt++
                if (retry === this) main.postDelayed(this, delays.getOrNull(attempt) ?: 9000L)
            }
        }
        retry = task
        say("Connection lost · reconnecting…")
        main.postDelayed(task, delays[0])
    }

    private fun confirm(device: BluetoothDevice) {
        stopAttempts()
        val changed = device != live
        live = device
        val label = name(slot)
        touch.updateLabel(label)
        say("Connected to $label")
        if (!changed) return
        motion.cancel()
        send(0, 0, 0, 0, 0, retryOnFailure = false)
        if (live != null) buzz()
    }

    internal fun wifiConfirmed() {
        motion.cancel()
        buttons = 0
        val label = name(slot)
        touch.updateLabel(label)
        say("Connected to $label over " + routeName(slot))
        buzz()
    }

    private fun buzz() {
        if (prefs.getBoolean("buzz", true)) {
            val vibrator = getSystemService(VibratorManager::class.java)?.defaultVibrator ?: return
            val pulses =
                LongArray((slot + 1) * 2) { i ->
                    when {
                        i == 0 -> 0L
                        i % 2 == 1 -> 65L
                        else -> 105L
                    }
                }
            if (vibrator.hasVibrator()) vibrator.vibrate(VibrationEffect.createWaveform(pulses, -1))
        }
    }

    fun disconnect() {
        if (wifi.busy) {
            neutral()
            wifi.stop()
            paused = true
            prefs.edit().putBoolean("paused", true).apply()
            return say("Disconnected · choose Connect to resume")
        }
        if (!connected()) return
        val target = live ?: return
        val profile = hid ?: return
        neutral()
        stopAttempts()
        paused = true
        prefs.edit().putBoolean("paused", true).apply()
        live = null
        say("Disconnecting…")
        profile.disconnect(target)
        main.postDelayed(
            {
                if (!paused || !ready || pairing || !matches(target) || hid !== profile)
                    return@postDelayed
                if (profile.getConnectionState(target) == STATE_DISCONNECTED)
                    say("Disconnected · choose Connect to resume")
                else {
                    say("Input paused · Bluetooth is still disconnecting")
                    profile.disconnect(target)
                }
            },
            2500,
        )
    }

    fun connect() {
        stopAttempts()
        if (isWifi() && !pairing) return startMouse()
        val profile = hid ?: return startMouse()
        val bluetooth = adapter ?: return startMouse()
        if (!ready || !allowed() || !bluetooth.isEnabled) return startMouse()
        if (pairing) return say("Pair on the Mac, then assign a slot.")
        if (paused) {
            profile.connectedDevices.forEach { profile.disconnect(it) }
            return say("Disconnected · choose Connect to resume")
        }
        for (device in profile.connectedDevices) {
            if (matches(device)) return confirm(device)
            say("Disconnecting previous device…")
            if (!profile.disconnect(device)) say("Could not disconnect. Open Settings.")
            return
        }
        if (address(slot).isEmpty()) return say("Assign a paired Mac to start")
        val target = bluetooth.getRemoteDevice(address(slot))
        if (target.bondState != BluetoothDevice.BOND_BONDED)
            return say("Pair this Mac again and assign it")
        say("Connecting to " + name(slot) + "…")
        if (profile.getConnectionState(target) == STATE_DISCONNECTED && !profile.connect(target))
            say("Connection failed · select a device to reconnect")
        val check = Runnable {
            connectionCheck = null
            if (ready && !paused && !pairing && matches(target) && !connected() &&
                hid === profile && allowed()
            ) {
                if (profile.getConnectionState(target) == STATE_CONNECTED) confirm(target)
                else say("No connection yet. Try connecting from the Mac.")
            }
        }
        connectionCheck = check
        main.postDelayed(check, 9000)
    }

    fun wifiBusy() = wifi.busy

    fun choose(i: Int, mac: String, edit: SharedPreferences.Editor = prefs.edit()) {
        if (!active || i !in 0 until count) return
        neutral()
        stopAttempts()
        wifi.stop()
        if (mac.startsWith("wifi:")) closeBluetooth()
        live = null
        pairing = false
        pairOnReady = false
        if (address(i) != mac) WifiStore.forget(edit, address(i))
        slot = i
        paused = false
        edit.putBoolean("paused", false).putInt("slot", i).putString("mac$i", mac).apply()
        loadSpeed()
        say("Selecting " + name(slot))
        if (isWifi() && !lanAllowed()) {
            requestWifiFor = -1
            requestPermissions(arrayOf(android.Manifest.permission.ACCESS_LOCAL_NETWORK), 2)
        } else connect()
    }

    override fun swap(direction: Int) {
        for (k in 1 until count) {
            val i = (slot + count + direction * k) % count
            if (address(i).isNotEmpty()) return choose(i, address(i))
        }
        settings()
    }

    override fun report(buttons: Int, x: Int, y: Int, wheel: Int, pan: Int) =
        send(buttons, x, y, wheel, pan, retryOnFailure = true)

    private fun send(buttons: Int, x: Int, y: Int, wheel: Int, pan: Int, retryOnFailure: Boolean) {
        if (wifi.online) {
            if (wifi.report(buttons, x, y, wheel, pan) &&
                trial != null && (x != 0 || y != 0 || wheel != 0 || pan != 0)
            ) trial?.submitted(SystemClock.uptimeMillis())
            return
        }
        // Only confirm() sets live, after matching the selected address. Slot
        // changes clear it before switching or preserve the same paired device.
        if (!ready) return
        val device = live ?: return
        this.buttons = buttons
        packet[0] = buttons.toByte()
        packet[1] = x.toByte()
        packet[2] = y.toByte()
        packet[3] = wheel.toByte()
        packet[4] = pan.toByte()
        if (hid?.sendReport(device, 0, packet) != true) {
            live = null
            this.buttons = 0
            // Do not loop if even the initial neutral report is rejected.
            motion.cancel()
            if (retryOnFailure) reconnectAfterDrop(device)
            else say("Report failed · reconnect in Settings")
        } else if (trial != null && (x != 0 || y != 0 || wheel != 0 || pan != 0)) {
            trial?.submitted(SystemClock.uptimeMillis())
        }
    }

    internal fun say(status: String) {
        message = status
        wake()
        touch.invalidate()
        controls?.refresh()
    }

    fun recover() {
        when {
            !allowed() -> requestPermissions(permissions, 1)
            adapter?.isEnabled == false ->
                startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            else -> {
                pairing = false
                connect()
            }
        }
    }

    fun pair() {
        if (!allowed() || adapter?.isEnabled != true) return recover()
        neutral()
        stopAttempts()
        wifi.stop()
        pairing = true
        val profile = hid
        if (!ready || profile == null) {
            pairOnReady = true
            return startMouse()
        }
        pairOnReady = false
        profile.connectedDevices.forEach { profile.disconnect(it) }
        live = null
        say("Find this phone on the Mac, pair, then assign a slot.")
        try {
            startActivity(
                Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                    .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120)
            )
        } catch (e: ActivityNotFoundException) {
            pairing = false
            say("Use Android Bluetooth settings to pair.")
        }
    }

    private var trial: Trial? = null
    var lastTrial = ""
        private set

    private fun charge(): Int {
        val battery = getSystemService(BatteryManager::class.java) ?: return -1
        return if (battery.isCharging) -1
        else battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
    }

    fun startTrial() {
        closeSettings()
        trial = Trial(SystemClock.uptimeMillis(), charge())
    }

    private val back = OnBackInvokedCallback { controls?.back() }

    internal fun applyOrientation() {
        val degrees = prefs.getInt(PadOrientation.KEY, PadOrientation.SYSTEM)
        val request = PadOrientation.request(degrees)
        if (requestedOrientation != request) requestedOrientation = request
    }

    override fun settings() {
        if (controls != null) return
        trial?.let {
            lastTrial = it.result(SystemClock.uptimeMillis(), charge())
            trial = null
        }
        motion.cancel()
        wake()
        controls = Controls(this)
        root.addView(controls)
        onBackInvokedDispatcher.registerOnBackInvokedCallback(0, back)
        touch.invalidate()
    }

    fun closeSettings() {
        val panel = controls ?: return
        panel.stopWifiSetup()
        onBackInvokedDispatcher.unregisterOnBackInvokedCallback(back)
        root.removeView(panel)
        controls = null
        fadeEnabled = prefs.getBoolean("fade", false)
        // Reordering or removing another slot can change the connected slot's letter.
        if (connected()) touch.updateLabel(name(slot))
        immerse()
        wake()
        touch.invalidate()
        if (pairing) {
            pairing = false
            connect()
        }
    }

    private inner class Touch : View(this@Pad) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.RIGHT
            textSize = dp(12).toFloat()
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        private var deviceLabel = ""
        private var routeIcon: Glyph? = null
        private var iconOffset = 0f
        private var cornerRight = 0
        private var cornerTop = 0

        override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
            val safe = insets.getInsets(WindowInsets.Type.displayCutout())
            cornerRight = safe.right
            // Keep the label below a centre camera while leaving room for the dots.
            cornerTop = maxOf(0, safe.top - dp(9))
            invalidate()
            return super.onApplyWindowInsets(insets)
        }

        fun updateLabel(deviceName: String) {
            val letter = Slots.letter(slot)
            val title = if (deviceName == "Device $letter") "[$letter]" else "[$letter] $deviceName"
            deviceLabel =
                TextUtils.ellipsize(
                        title.replace('\n', ' ').replace('\r', ' '),
                        labelPaint,
                        dp(156).toFloat(),
                        TextUtils.TruncateAt.END,
                    )
                    .toString()
            routeIcon = Glyph(routeName(slot), color(slot), dp(14))
            iconOffset = labelPaint.measureText(deviceLabel) + dp(19)
        }

        private var dragPointer = MotionEvent.INVALID_POINTER_ID
        private var fingers = 0
        private var corner = false
        private val hold = Runnable { motion.hold(fingers) }

        init {
            setBackgroundColor(Color.BLACK)
        }

        override fun onDraw(canvas: Canvas) {
            if (faded || controls != null) return
            val w = width.toFloat()
            val h = height.toFloat()
            val online = connected()
            if (online && prefs.getBoolean("border", true)) {
                val inset = dp(2).toFloat()
                val radius = dp(24).toFloat()
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = inset
                paint.color = color(slot)
                canvas.drawRoundRect(inset, inset, w - inset, h - inset, radius, radius, paint)
            }
            paint.style = Paint.Style.FILL
            paint.color = 0xff9ca7ac.toInt()
            for (i in -1..1) canvas.drawCircle(
                w - cornerRight - dp(36) + i * dp(8),
                (cornerTop + dp(48)).toFloat(),
                dp(2).toFloat(),
                paint,
            )
            if (online) {
                labelPaint.color = color(slot)
                val right = w - cornerRight - dp(22)
                canvas.drawText(deviceLabel, right, (cornerTop + dp(32)).toFloat(), labelPaint)
                canvas.save()
                canvas.translate(right - iconOffset, (cornerTop + dp(20)).toFloat())
                routeIcon?.draw(canvas)
                canvas.restore()
            } else {
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = dp(14).toFloat()
                while (paint.measureText(message) > w - dp(32) && paint.textSize > dp(9)) paint
                    .textSize -= 1f
                canvas.drawText(message, w / 2, h / 2, paint)
                canvas.drawText("Tap ••• for settings", w / 2, h / 2 + dp(28), paint)
            }
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            wake()
            val action = e.actionMasked
            val nearCorner = e.x > width - cornerRight - dp(68) && e.y < cornerTop + dp(76)
            if (action == MotionEvent.ACTION_DOWN) corner = nearCorner
            if (corner) {
                if (action == MotionEvent.ACTION_UP && nearCorner) settings()
                return true
            }
            if (action == MotionEvent.ACTION_MOVE) trial?.move(e.eventTime)
            if (action == MotionEvent.ACTION_DOWN) dragPointer = e.getPointerId(0)
            if (motion.dragging) {
                // Indices can change when another finger lands or lifts. Follow
                // the original ID until it leaves, then anchor at the survivor.
                val density = resources.displayMetrics.density
                when (action) {
                    MotionEvent.ACTION_MOVE -> {
                        val i = e.findPointerIndex(dragPointer)
                        if (i >= 0) motion.move(1, e.getX(i) / density, e.getY(i) / density)
                        else motion.cancel()
                    }
                    MotionEvent.ACTION_POINTER_UP -> {
                        if (e.getPointerId(e.actionIndex) == dragPointer) {
                            val i = if (e.actionIndex == 0) 1 else 0
                            dragPointer = e.getPointerId(i)
                            motion.rebase(1, e.getX(i) / density, e.getY(i) / density)
                        }
                    }
                    MotionEvent.ACTION_UP -> motion.end(e.eventTime)
                    MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_DOWN -> motion.cancel()
                }
                if (action != MotionEvent.ACTION_DOWN) return true
            }
            val skip = if (action == MotionEvent.ACTION_POINTER_UP) e.actionIndex else -1
            fingers = e.pointerCount - (if (skip < 0) 0 else 1)
            var cx = 0f
            var cy = 0f
            for (i in 0 until e.pointerCount) if (i != skip) {
                cx += e.getX(i)
                cy += e.getY(i)
            }
            val scale = fingers * resources.displayMetrics.density
            cx /= scale
            cy /= scale
            if (action != MotionEvent.ACTION_MOVE) removeCallbacks(hold)
            when (action) {
                MotionEvent.ACTION_DOWN -> motion.begin(cx, cy, e.eventTime)
                MotionEvent.ACTION_POINTER_DOWN,
                MotionEvent.ACTION_POINTER_UP -> {
                    motion.rebase(fingers, cx, cy)
                    if (fingers == 3) postDelayed(hold, 550)
                }
                MotionEvent.ACTION_MOVE -> motion.move(fingers, cx, cy)
                MotionEvent.ACTION_UP -> motion.end(e.eventTime)
                MotionEvent.ACTION_CANCEL -> motion.cancel()
            }
            return true
        }
    }
}
