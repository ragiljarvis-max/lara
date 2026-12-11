package net.ragiljarvis.lara.service

import lara.DnsttClient
import lara.Lara
import net.ragiljarvis.lara.AppConfig
import net.ragiljarvis.lara.dto.entities.ProfileItem
import net.ragiljarvis.lara.enums.EConfigType
import net.ragiljarvis.lara.util.LogUtil

/**
 * Manages the lifecycle of the DNSTT DNS-tunnel client (gomobile .aar).
 *
 * The bridge opens a local TCP listener on 127.0.0.1:[AppConfig.PORT_DNSTT] and pipes
 * every accepted connection through the DNS tunnel to the seller's dnstt-server, which
 * resolves the destination via its own server-side SOCKS5 proxy. The Xray "socks"
 * outbound generated for a DNSTT profile points at this listener, so the bridge must be
 * running before the core dials that outbound.
 *
 * It is a raw pipe: per-connection destinations are resolved server-side, so no SOCKS5
 * negotiation happens locally. The optional username/password on the profile are the
 * server-side SOCKS5 credentials and are carried by the Xray socks outbound instead.
 */
object DnsttBridgeManager {

    private const val TAG = "${AppConfig.TAG}/DnsttBridge"

    private val lock = Any()
    private var client: DnsttClient? = null

    fun isRunning(): Boolean = synchronized(lock) { client?.isRunning == true }

    /**
     * Starts the DNS-tunnel bridge for [config].
     *
     * Note: socket-protection (excluding the tunnel's UDP socket from VPN routing to
     * avoid a loop in full-device VPN mode) is NOT wired — gomobile skips binding
     * DnsttClient.SetProtectSocket because it takes a Go func parameter. Works in
     * proxy-only mode; full VPN mode may need routing-level exclusion instead.
     *
     * @param config the active DNSTT profile (server=dns resolver, authority=ns, publicKey).
     * @return true if the client reports it is running and listening.
     */
    fun start(config: ProfileItem): Boolean {
        synchronized(lock) {
            stopLocked()
            if (config.configType != EConfigType.DNSTT) return false

            val dns = config.server.orEmpty().trim()
            val ns = config.authority.orEmpty().trim()
            val pbk = config.publicKey.orEmpty().trim()
            if (dns.isEmpty() || ns.isEmpty() || pbk.isEmpty()) {
                LogUtil.e(TAG, "DNSTT profile missing dns/ns/publicKey; cannot start bridge")
                return false
            }

            val listen = "${AppConfig.LOOPBACK}:${AppConfig.PORT_DNSTT}"
            return try {
                val c = Lara.newDnsttClient(dns, ns, pbk, listen)
                c.start()
                client = c
                val running = c.isRunning
                LogUtil.i(TAG, "DNSTT bridge ${if (running) "started" else "did not start"} on $listen")
                running
            } catch (e: Exception) {
                LogUtil.e(TAG, "Failed to start DNSTT bridge", e)
                client = null
                false
            }
        }
    }

    fun stop() {
        synchronized(lock) { stopLocked() }
    }

    private fun stopLocked() {
        client?.let { c ->
            try {
                c.stop()
            } catch (e: Exception) {
                LogUtil.e(TAG, "Failed to stop DNSTT bridge", e)
            }
        }
        client = null
    }
}
