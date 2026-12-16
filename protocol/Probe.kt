package com.slpixe.glide

import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketAddress
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

// Each Mac has an independent temporary identity. Redirect only the socket
// destination. All pairing, authentication and movement use production code.
private class TestMac(host: String, port: Int) {
    private val ip = WifiLink.address("192.168.1.100")!!
    private val destination = InetSocketAddress(host, port)
    private val factory = {
        object : Socket() {
            override fun connect(endpoint: SocketAddress, timeout: Int) = super.connect(destination, timeout)
        }
    }
    private lateinit var key: Credential
    @Volatile private var dropped: WifiLink.Failure? = null

    fun checkSession() = check(dropped == null) { "Unexpected disconnect: $dropped" }

    fun pair() {
        val result = CompletableFuture<Credential>()
        WifiLink(ip, factory, object : WifiLink.Events {
            override fun code(link: WifiLink, id: String, code: String) {
                println("COMPARE $code")
                link.confirm()
            }
            override fun paired(link: WifiLink, name: String, key: Credential) {
                if (name == "Test Mac") result.complete(key)
                else result.completeExceptionally(AssertionError("Wrong name"))
            }
            override fun failed(link: WifiLink, reason: WifiLink.Failure) {
                result.completeExceptionally(AssertionError("Pairing failed: $reason"))
            }
        }).start()
        key = result.get(8, TimeUnit.SECONDS)
    }

    fun rejectWrongPin() {
        val result = CompletableFuture<WifiLink.Failure>()
        val attempt = WifiLink(ip, factory, object : WifiLink.Events {
            override fun failed(link: WifiLink, reason: WifiLink.Failure) { result.complete(reason) }
            override fun connected(link: WifiLink) {
                result.completeExceptionally(AssertionError("Trusted a changed certificate"))
                link.close()
            }
        }) { Credential(ByteArray(32), key.token) }
        attempt.start()
        check(result.get(8, TimeUnit.SECONDS) == WifiLink.Failure.IDENTITY)
    }

    fun connect(): WifiLink {
        val result = CompletableFuture<WifiLink>()
        val next = WifiLink(ip, factory, object : WifiLink.Events {
            override fun connected(link: WifiLink) { result.complete(link) }
            override fun failed(link: WifiLink, reason: WifiLink.Failure) {
                dropped = reason
                result.completeExceptionally(AssertionError("Connection failed: $reason"))
            }
        }) { key }
        next.start()
        return result.get(8, TimeUnit.SECONDS)
    }
}

fun main(args: Array<String>) {
    val hosts = args.drop(1).map { TestMac(args[0], it.toInt()) }
    check(hosts.size == 2)
    hosts.forEach { it.pair() }
    hosts.first().rejectWrongPin()
    var selected = 0
    var switches = 0
    val prior = System.nanoTime()
    var live = hosts[selected].connect()
    println("Authenticated after " + (System.nanoTime() - prior) / 1_000_000 + " ms in the test environment")
    val motion = Motion(object : Motion.Output {
        override fun report(buttons: Int, x: Int, y: Int, wheel: Int, pan: Int) {
            check(live.offer(buttons, x, y, wheel, pan))
        }
        override fun swap(direction: Int) {
            check(direction == (if (selected == 0) 1 else -1))
            hosts[selected].checkSession()
            live.close()
            check(!live.offer(1, 0, 0, 0, 0))
            selected += direction
            live = hosts[selected].connect()
            switches++
        }
        override fun settings() = error("Unexpected settings")
    })
    motion.speed = 1f
    motion.acceleration = false
    try {
        motion.begin(10f, 10f, 0)
        motion.end(40)
        motion.begin(10f, 10f, 100)
        motion.move(1, 50f, 50f)
        motion.rebase(1, 10f, 10f)
        motion.move(1, 80f, 60f)
        Thread.sleep(5200) // heartbeat keeps an idle held button down
        motion.end(5500)
        check(live.offer(8, 0, 0, 0, 0))
        check(live.offer(0, 0, 0, 0, 0))
        Thread.sleep(150)

        // One horizontal swipe must switch exactly once even as the fingers
        // keep moving. Encode the swipe number and destination in the next move.
        repeat(20) { i ->
            val start = 6000 + i * 1000L
            val direction = if (i % 2 == 0) 1 else -1
            motion.begin(110f, 50f, start)
            motion.rebase(2, 130f, 50f)
            motion.rebase(3, 150f, 50f)
            for (s in 1..12) motion.move(3, 150f + direction * s * 10, 50f)
            motion.rebase(2, 100f, 50f)
            motion.rebase(1, 80f, 50f)
            motion.end(start + 175)
            check(switches == i + 1 && selected == (i + 1) % 2)
            motion.begin(30f, 20f, start + 250)
            motion.move(1, 40f + i, 40f + selected * 10)
            motion.end(start + 400)
            Thread.sleep(150) // let the writer deliver the move before closing the session
        }
    } finally {
        live.close()
    }
    hosts.forEach { it.checkSession() }
}
