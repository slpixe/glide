package com.slpixe.glide

import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager

internal class Credential(val pin: ByteArray, val token: ByteArray) {
    init {
        require(pin.size == 32 && token.size == 32)
    }

    val id get() = WifiLink.id(pin)
}

/** One TLS session for either pairing or mouse input. No Android API dependencies. */
internal class WifiLink(
    val host: Inet4Address,
    private val socketFactory: () -> Socket,
    private val events: Events,
    private val credential: (() -> Credential)? = null,
) {
    companion object {
        const val PORT = 41256
        private const val FRAME = 5
        private const val PING = 128
        private const val PONG = 129

        // Never resolve a user-typed name through public DNS.
        fun address(text: String): Inet4Address? {
            val parts = text.split('.')
            if (parts.size != 4) return null
            val bytes = ByteArray(4)
            for (i in parts.indices) {
                val s = parts[i]
                if (s.length !in 1..3 || s.any { it !in '0'..'9' }) return null
                val value = s.toInt()
                if (value !in 0..255 || value.toString() != s) return null
                bytes[i] = value.toByte()
            }
            val ip = InetAddress.getByAddress(bytes) as Inet4Address
            return if (ip.isSiteLocalAddress || tunnel(ip)) ip else null
        }

        fun tunnel(ip: InetAddress): Boolean {
            if (ip !is Inet4Address) return false
            val bytes = ip.address
            val b = bytes[1].toInt() and 255
            val c = bytes[2].toInt() and 255
            return bytes[0].toInt() == 100 && b in 64..127 &&
                !(b == 100 && (c == 0 || c == 100)) && !(b == 115 && c in 92..93)
        }

        fun id(pin: ByteArray): String {
            val hex = "0123456789abcdef"
            return buildString(69) {
                append("wifi:")
                for (b in pin) {
                    append(hex[(b.toInt() and 255) shr 4])
                    append(hex[b.toInt() and 15])
                }
            }
        }

        private fun hash(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)

        fun commitment(phone: ByteArray, pin: ByteArray) =
            hash("Glide/1/commit".toByteArray() + phone + pin)

        fun code(phone: ByteArray, mac: ByteArray, pin: ByteArray): String {
            val bytes = hash("Glide/1/check".toByteArray() + phone + mac + pin)
            var n = 0L
            for (i in 0..3) n = (n shl 8) or (bytes[i].toLong() and 255)
            val digits = (n % 100000000L).toString().padStart(8, '0')
            return digits.take(4) + " " + digits.takeLast(4)
        }
    }

    enum class Failure(val hint: String) {
        NETWORK("Mac unavailable. Check Wi-Fi and Glide Receiver."),
        IDENTITY("Receiver identity changed. Check the Mac and reassign this slot."),
        KEY("Pairing key unavailable. Reassign the Wi-Fi slot."),
        REVOKED("Phone not recognised. Pair again in Glide Receiver."),
        ACCESS("Allow Glide Receiver in Accessibility on the Mac, then connect."),
        REJECTED("Pairing cancelled or expired. Choose Pair phone on the Mac and try again."),
        DROPPED("Wi-Fi disconnected · choose Connect to resume"),
    }

    interface Events {
        // All callbacks are from the worker. Owners dispatch to the UI and verify link identity.
        fun code(link: WifiLink, id: String, code: String) {}
        fun paired(link: WifiLink, name: String, key: Credential) {}
        fun connected(link: WifiLink) {}
        fun failed(link: WifiLink, reason: Failure)
    }

    private class Leaf(private val expected: ByteArray?) : X509TrustManager {
        lateinit var pin: ByteArray
        override fun getAcceptedIssuers() = emptyArray<X509Certificate>()
        override fun checkClientTrusted(chain: Array<X509Certificate>, type: String) {
            throw CertificateException("Not a server")
        }

        override fun checkServerTrusted(chain: Array<X509Certificate>, type: String) {
            val cert = chain.singleOrNull() ?: throw CertificateException()
            cert.checkValidity()
            try {
                cert.verify(cert.publicKey)
            } catch (e: Exception) {
                throw CertificateException(e)
            }
            pin = hash(cert.encoded)
            // An unknown leaf is allowed only on the interactive pairing path.
            // That path binds the comparison code to this exact leaf.
            if (expected != null && !MessageDigest.isEqual(pin, expected)) throw CertificateException()
        }
    }

    private val lock = Object()
    private val queue = ByteArray(FRAME * 128)
    private var head = 0
    private var size = 0
    private var approved = false
    @Volatile private var cancelled = false
    @Volatile private var raw: Socket? = null
    @Volatile private var broken = false

    fun start() {
        Thread({ run() }, "Glide Wi-Fi").start()
    }

    fun confirm() = synchronized(lock) {
        approved = true
        lock.notifyAll()
    }

    fun close() {
        cancelled = true
        synchronized(lock) { lock.notifyAll() }
        // Wake a connect, handshake or blocking read without doing network I/O on Android's UI.
        if (raw != null) Thread({ closeSocket() }, "Glide close").start()
    }

    private fun closeSocket() {
        try { raw?.close() } catch (_: IOException) {}
    }

    /** The UI never waits on the network and never allocates a report object. */
    fun offer(buttons: Int, x: Int, y: Int, wheel: Int, pan: Int): Boolean {
        synchronized(lock) {
            if (cancelled || broken) return false
            if (size < queue.size) {
                val tail = (head + size) % queue.size
                queue[tail] = buttons.toByte()
                queue[tail + 1] = x.toByte()
                queue[tail + 2] = y.toByte()
                queue[tail + 3] = wheel.toByte()
                queue[tail + 4] = pan.toByte()
                size += FRAME
                if (size == FRAME) lock.notifyAll()
                return true
            }
            // Never silently drop a button-up behind a saturated connection.
            broken = true
            lock.notifyAll()
        }
        Thread({ closeSocket() }, "Glide overflow").start()
        return false
    }

    private fun run() {
        var reason = Failure.NETWORK
        try {
            val key = if (credential == null) null else {
                reason = Failure.KEY
                credential.invoke()
            }
            reason = Failure.NETWORK
            if (cancelled) return
            if (!host.isSiteLocalAddress && !tunnel(host)) throw IOException()
            val socket = socketFactory()
            raw = socket
            if (cancelled) return
            socket.tcpNoDelay = true
            socket.connect(InetSocketAddress(host, PORT), 2500)
            if (tunnel(host) && !tunnel(socket.localAddress)) throw IOException()
            val leaf = Leaf(key?.pin)
            val context = SSLContext.getInstance("TLS")
            context.init(null, arrayOf(leaf), null)
            val tls = context.socketFactory.createSocket(socket, host.hostAddress, PORT, true) as SSLSocket
            tls.enabledProtocols = arrayOf("TLSv1.3")
            tls.soTimeout = 4500
            try {
                tls.startHandshake()
            } catch (e: SSLException) {
                if (key != null) reason = Failure.IDENTITY
                throw e
            }
            if (cancelled) return
            val input = DataInputStream(tls.inputStream)
            val output = tls.outputStream
            if (key == null) {
                reason = Failure.REJECTED
                pair(leaf.pin, input, output, tls)
                return
            }
            // Also guard at the point where the credential would leave the phone.
            if (!MessageDigest.isEqual(leaf.pin, key.pin)) {
                reason = Failure.IDENTITY
                throw IOException()
            }
            output.write(byteArrayOf(16) + key.token)
            when (input.readUnsignedByte()) {
                17 -> Unit
                33 -> { reason = Failure.ACCESS; throw IOException() }
                else -> { reason = Failure.REVOKED; throw IOException() }
            }
            reason = Failure.DROPPED
            if (cancelled) return
            events.connected(this)
            Thread({ watch(input) }, "Glide heartbeat").start()
            write(output)
        } catch (_: Exception) {
            // Only a short, non-sensitive problem description is surfaced below.
        } finally {
            closeSocket()
            raw = null
            if (!cancelled) events.failed(this, reason)
        }
    }

    private fun pair(pin: ByteArray, input: DataInputStream, output: OutputStream, tls: SSLSocket) {
        val phone = ByteArray(32)
        SecureRandom().nextBytes(phone)
        output.write(byteArrayOf(1) + commitment(phone, pin))
        if (input.readUnsignedByte() != 2) throw IOException()
        val mac = ByteArray(32)
        input.readFully(mac)
        output.write(phone)
        events.code(this, id(pin), code(phone, mac, pin))
        val deadline = System.nanoTime() + 60_000_000_000L
        synchronized(lock) {
            while (!approved && !cancelled) {
                val ms = (deadline - System.nanoTime()) / 1_000_000L
                if (ms <= 0) throw IOException()
                lock.wait(ms)
            }
        }
        if (cancelled) return
        tls.soTimeout = ((deadline - System.nanoTime()) / 1_000_000L).toInt().coerceIn(1, 60000)
        output.write(4)
        if (input.readUnsignedByte() != 3) throw IOException()
        val token = ByteArray(32)
        input.readFully(token)
        val label = ByteArray(input.readUnsignedByte())
        input.readFully(label)
        val name = String(label, Charsets.UTF_8).filter { it.isLetterOrDigit() || it in " ._-" }
            .trim().take(30).ifEmpty { "Mac" }
        if (!cancelled) {
            // Pairing never accepts mouse input. A separate pinned session follows.
            cancelled = true
            events.paired(this, name, Credential(pin, token))
        }
    }

    private fun watch(input: DataInputStream) {
        try {
            while (!cancelled && !broken && input.read() == PONG) {}
        } catch (_: IOException) {
        } finally {
            broken = true
            synchronized(lock) { lock.notifyAll() }
            closeSocket()
        }
    }

    private fun write(output: OutputStream) {
        val ping = byteArrayOf(PING.toByte(), 0, 0, 0, 0)
        val batch = ByteArray(queue.size)
        var due = System.nanoTime() + 1_000_000_000L
        while (!cancelled && !broken) {
            val n: Int
            synchronized(lock) {
                while (size == 0 && !cancelled && !broken) {
                    val ms = (due - System.nanoTime()) / 1_000_000L
                    if (ms <= 0) break
                    lock.wait(ms)
                }
                if (cancelled || broken) return
                n = size
                val first = minOf(n, queue.size - head)
                queue.copyInto(batch, 0, head, head + first)
                if (n > first) queue.copyInto(batch, first, 0, n - first)
                head = (head + n) % queue.size
                size = 0
            }
            if (n > 0) output.write(batch, 0, n)
            val now = System.nanoTime()
            if (due - now < 1_000_000L) {
                output.write(ping)
                due = now + 1_000_000_000L
            }
        }
    }
}
