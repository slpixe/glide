package com.slpixe.glide

import android.content.Context
import android.net.ConnectivityManager
import android.net.IpPrefix
import android.net.Network
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import java.net.Inet4Address
import java.net.InetAddress
import java.net.Socket

/** Use the physical Wi-Fi for LAN discovery. A literal Tailscale address selects the VPN. */
internal class Lan private constructor(
    val network: Network,
    private val prefixes: List<IpPrefix>,
    private val tunnel: Boolean = false,
) {
    companion object {
        fun route(context: Context, ip: Inet4Address): Lan? {
            if (!WifiLink.tunnel(ip)) return current(context)?.takeIf { it.accepts(ip) }
            val manager = context.getSystemService(ConnectivityManager::class.java) ?: return null
            val network = manager.activeNetwork ?: return null
            val caps = manager.getNetworkCapabilities(network) ?: return null
            if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return null
            val props = manager.getLinkProperties(network) ?: return null
            if (props.linkAddresses.none { WifiLink.tunnel(it.address) }) return null
            if (props.routes.none { it.matches(ip) }) return null
            return Lan(network, emptyList(), tunnel = true)
        }

        @Suppress("DEPRECATION")
        fun current(context: Context): Lan? {
            val manager = context.getSystemService(ConnectivityManager::class.java) ?: return null
            for (network in manager.allNetworks) {
                val caps = manager.getNetworkCapabilities(network) ?: continue
                if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
                val props = manager.getLinkProperties(network) ?: continue
                val prefixes = props.linkAddresses.filter {
                    it.address is Inet4Address && it.address.isSiteLocalAddress && it.prefixLength in 1..30
                }.map { IpPrefix(it.address, it.prefixLength) }
                if (prefixes.isNotEmpty()) return Lan(network, prefixes)
            }
            return null
        }
    }

    fun accepts(ip: InetAddress) =
        ip is Inet4Address && ip.isSiteLocalAddress && prefixes.any { it.contains(ip) }

    // Let Android apply its active per-app VPN routing. WifiLink also checks
    // the chosen local address before starting TLS or disclosing any credential.
    fun socket() = if (tunnel) Socket() else network.socketFactory.createSocket()
}

/** Browse only on the selected Wi-Fi network. Service names are untrusted display hints. */
internal class Receivers(
    private val context: Context,
    private val lan: Lan,
    private val found: (String, Inet4Address?) -> Unit,
) : NsdManager.DiscoveryListener {
    private val manager = context.getSystemService(NsdManager::class.java)
    private val callbacks = mutableMapOf<String, NsdManager.ServiceInfoCallback>()
    private var closed = false

    fun start() {
        try {
            manager?.discoverServices(
                "_glidepad._tcp", NsdManager.PROTOCOL_DNS_SD, lan.network, context.mainExecutor, this
            )
        } catch (_: RuntimeException) {
            // Manual address entry is always available, even without multicast.
            close()
        }
    }

    fun close() {
        if (closed) return
        closed = true
        try { manager?.stopServiceDiscovery(this) } catch (_: RuntimeException) {}
        callbacks.values.toList().forEach { unregister(it) }
        callbacks.clear()
    }

    private fun unregister(callback: NsdManager.ServiceInfoCallback) {
        try { manager?.unregisterServiceInfoCallback(callback) } catch (_: RuntimeException) {}
    }

    override fun onServiceFound(info: NsdServiceInfo) {
        val label = info.serviceName ?: return
        if (closed || label in callbacks || callbacks.size >= 12 ||
            !label.matches(Regex("Glide [0-9a-f]{10}( \\([0-9]+\\))?"))) return
        val callback = object : NsdManager.ServiceInfoCallback {
            override fun onServiceUpdated(service: NsdServiceInfo) {
                if (closed || callbacks[label] !== this || service.port != WifiLink.PORT) return
                val ip = service.hostAddresses.firstOrNull { lan.accepts(it) } as? Inet4Address
                found(label, ip)
            }
            override fun onServiceLost() {
                if (!closed && callbacks[label] === this) found(label, null)
            }
            override fun onServiceInfoCallbackRegistrationFailed(error: Int) {
                if (callbacks[label] === this) callbacks.remove(label)
            }
            override fun onServiceInfoCallbackUnregistered() {}
        }
        callbacks[label] = callback
        try {
            manager?.registerServiceInfoCallback(info, context.mainExecutor, callback)
        } catch (_: RuntimeException) { callbacks.remove(label) }
    }

    override fun onServiceLost(info: NsdServiceInfo) {
        if (closed) return
        callbacks.remove(info.serviceName)?.let { unregister(it) }
        found(info.serviceName, null)
    }
    override fun onDiscoveryStarted(type: String) {}
    override fun onDiscoveryStopped(type: String) {}
    override fun onStartDiscoveryFailed(type: String, code: Int) { close() }
    override fun onStopDiscoveryFailed(type: String, code: Int) {}
}
