package de.irondrax.terminaler.mobile.ssh

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

data class FoundDevice(val ip: String, val name: String, val banner: String, val description: String, val self: Boolean)

/** Sucht im lokalen Netzwerk (WLAN) nach Geräten, auf denen ein SSH-Dienst läuft – wie die Desktop-Version. */
object NetworkScanner {

    /** Eigene IPv4-Adressen in privaten Netzen (z. B. 192.168.178.34). */
    fun localAddresses(): List<String> = try {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback && !it.isVirtual }
            // Mobilfunk-Schnittstellen (rmnet, ccmni …) überspringen, nur WLAN/Ethernet durchsuchen.
            .filterNot { Regex("^(rmnet|ccmni|pdp|tun|dummy|p2p)", RegexOption.IGNORE_CASE).containsMatchIn(it.name) }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .map { it.hostAddress.orEmpty() }
            .filter { isPrivate(it) }
            .distinct()
    } catch (_: Exception) {
        emptyList()
    }

    fun isPrivate(ip: String): Boolean {
        val p = ip.split(".").mapNotNull { it.toIntOrNull() }
        if (p.size != 4) return false
        return p[0] == 10 || (p[0] == 172 && p[1] in 16..31) || (p[0] == 192 && p[1] == 168)
    }

    suspend fun scan(
        port: Int = 22,
        addresses: List<String> = localAddresses(),
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): List<FoundDevice> = withContext(Dispatchers.IO) {
        val targets = addresses.map { it.substringBeforeLast('.') }.distinct().flatMap { prefix ->
            (1..254).map { "$prefix.$it" }
        }
        if (targets.isEmpty()) return@withContext emptyList()
        val done = AtomicInteger(0)
        val limit = Semaphore(64)
        val found = coroutineScope {
            targets.map { ip ->
                async {
                    limit.withPermit {
                        val banner = probe(ip, port)
                        val n = done.incrementAndGet()
                        if (n % 8 == 0 || n == targets.size) onProgress(n, targets.size)
                        banner?.takeIf { it.startsWith("SSH-") }?.let { ip to it }
                    }
                }
            }.awaitAll().filterNotNull()
        }
        coroutineScope {
            found.map { (ip, banner) ->
                async {
                    FoundDevice(
                        ip = ip,
                        name = reverseName(ip),
                        banner = banner,
                        description = describe(banner),
                        self = ip in addresses,
                    )
                }
            }.awaitAll()
        }.sortedBy { ipNum(it.ip) }
    }

    /** Liefert die SSH-Begrüßung (z. B. "SSH-2.0-OpenSSH_9.6p1 Ubuntu-3ubuntu13") oder null. */
    private fun probe(ip: String, port: Int): String? = try {
        Socket().use { s ->
            s.connect(InetSocketAddress(ip, port), 700)
            s.soTimeout = 1200
            val buf = ByteArray(256)
            val sb = StringBuilder()
            try {
                while (!sb.contains('\n')) {
                    val n = s.getInputStream().read(buf)
                    if (n < 0) break
                    sb.append(String(buf, 0, n, Charsets.ISO_8859_1))
                }
            } catch (_: Exception) {
                // Keine Begrüßung – trotzdem ein offener Port.
            }
            sb.lineSequence().firstOrNull().orEmpty().trim()
        }
    } catch (_: Exception) {
        null
    }

    // DNS-Abfragen lassen sich nicht abbrechen: in eigenen Threads starten und höchstens 1,5 s warten.
    private val dnsPool = Executors.newCachedThreadPool { r -> Thread(r, "Terminaler-DNS").apply { isDaemon = true } }

    private fun reverseName(ip: String): String = try {
        dnsPool.submit<String> {
            val name = InetAddress.getByName(ip).canonicalHostName
            if (name == ip) "" else name
        }.get(1500, TimeUnit.MILLISECONDS)
    } catch (_: Exception) {
        ""
    }

    fun describe(banner: String): String = when {
        !banner.startsWith("SSH-") -> "Unbekanntes Gerät"
        Regex("ubuntu|debian|mint", RegexOption.IGNORE_CASE).containsMatchIn(banner) -> "Linux (Ubuntu/Mint/Debian)"
        Regex("raspbian", RegexOption.IGNORE_CASE).containsMatchIn(banner) -> "Raspberry Pi"
        Regex("openssh", RegexOption.IGNORE_CASE).containsMatchIn(banner) -> "Linux/Unix (OpenSSH)"
        Regex("dropbear", RegexOption.IGNORE_CASE).containsMatchIn(banner) -> "Router/Kleingerät"
        else -> "SSH-Gerät"
    }

    private fun ipNum(ip: String): Long = ip.split(".").fold(0L) { n, p -> n * 256 + (p.toLongOrNull() ?: 0) }
}
