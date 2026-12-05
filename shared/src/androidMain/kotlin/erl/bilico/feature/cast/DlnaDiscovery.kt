package erl.bilico.feature.cast

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.util.Log
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.StandardProtocolFamily
import java.net.StandardSocketOptions
import java.net.URI
import java.net.URL
import java.nio.ByteBuffer
import java.nio.channels.DatagramChannel
import java.nio.channels.SelectionKey
import java.nio.channels.Selector
import java.util.Collections

internal class DlnaDiscovery(
    private val context: Context,
    private val baseHttp: OkHttpClient,
) {
    suspend fun discover(timeoutMs: Long = 2600L): List<DlnaDevice> = withContext(Dispatchers.IO) {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = wifi?.createMulticastLock("BiliCO-SSDP")?.apply {
            setReferenceCounted(false)
            runCatching { acquire() }
        }
        val lanNetwork = findLanNetwork(context)
        val locations = Collections.synchronizedSet(LinkedHashSet<String>())
        try {
            val targets = listOf(
                "urn:schemas-upnp-org:service:AVTransport:1",
                "urn:schemas-upnp-org:device:MediaRenderer:1",
                "upnp:rootdevice",
                "ssdp:all",
            )
            val nicProbes = lanIpv4Interfaces().ifEmpty { listOf<LanInterface?>(null) }
            coroutineScope {
                nicProbes.map { nic ->
                    async(Dispatchers.IO) {
                        probeInterface(
                            nic = nic,
                            lanNetwork = lanNetwork,
                            targets = targets,
                            timeoutMs = timeoutMs,
                            locations = locations,
                        )
                    }
                }.awaitAll()
            }
        } finally {
            runCatching {
                if (lock?.isHeld == true) lock.release()
            }
        }

        val httpForLan = lanNetwork?.let { net ->
            baseHttp.newBuilder().socketFactory(net.socketFactory).build()
        } ?: baseHttp

        val fetched = coroutineScope {
            locations.toList().map { location ->
                async(Dispatchers.IO) {
                    coroutineContext.ensureActive()
                    runCatching { fetchDeviceDescription(httpForLan, location) }
                        .onFailure { err ->
                            Log.w(TAG, "fetchDeviceDescription failed: $location (${err.message})")
                        }
                        .getOrNull()
                }
            }.awaitAll()
        }

        fetched
            .filterNotNull()
            .distinctBy { it.avTransportControlUrl }
            .sortedBy { it.friendlyName.lowercase() }
    }

    private fun probeInterface(
        nic: LanInterface?,
        lanNetwork: Network?,
        targets: List<String>,
        timeoutMs: Long,
        locations: MutableSet<String>,
    ) {
        val channel = try {
            DatagramChannel.open(StandardProtocolFamily.INET)
        } catch (err: Throwable) {
            Log.w(TAG, "DatagramChannel.open failed: ${err.message}")
            return
        }
        var selector: Selector? = null
        try {
            channel.setOption(StandardSocketOptions.SO_REUSEADDR, true)
            channel.setOption(StandardSocketOptions.IP_MULTICAST_TTL, 4)
            if (nic != null) {
                runCatching { channel.setOption(StandardSocketOptions.IP_MULTICAST_IF, nic.nif) }
                    .onFailure { Log.w(TAG, "IP_MULTICAST_IF(${nic.nif.name}) failed: ${it.message}") }
            }

            val ipv4Wildcard = InetAddress.getByAddress(byteArrayOf(0, 0, 0, 0))
            channel.bind(InetSocketAddress(ipv4Wildcard, 0))
            lanNetwork?.let { net ->
                runCatching { net.bindSocket(channel.socket()) }
                    .onFailure { Log.w(TAG, "bindSocket(lanNetwork) failed: ${it.message}") }
            }
            channel.configureBlocking(false)
            val sel = Selector.open()
            selector = sel
            channel.register(sel, SelectionKey.OP_READ)

            val multicastDest = InetSocketAddress(InetAddress.getByName(SSDP_ADDRESS), SSDP_PORT)
            targets.forEach { st ->
                val payload = buildString {
                    append("M-SEARCH * HTTP/1.1\r\n")
                    append("HOST: $SSDP_ADDRESS:$SSDP_PORT\r\n")
                    append("MAN: \"ssdp:discover\"\r\n")
                    append("MX: 2\r\n")
                    append("ST: $st\r\n\r\n")
                }.toByteArray(Charsets.UTF_8)
                repeat(2) {
                    runCatching {
                        channel.send(ByteBuffer.wrap(payload), multicastDest)
                    }.onFailure { err ->
                        Log.w(TAG, "SSDP send($st, nic=${nic?.nif?.name}) failed: ${err.message}")
                    }
                }
            }

            val deadline = System.currentTimeMillis() + timeoutMs
            val readBuf = ByteBuffer.allocate(8192)
            while (true) {
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0L) break
                val ready = sel.select(remaining.coerceAtMost(350L))
                if (ready <= 0) continue
                sel.selectedKeys().clear()
                while (true) {
                    readBuf.clear()
                    val sender = channel.receive(readBuf) ?: break
                    readBuf.flip()
                    val bytes = ByteArray(readBuf.remaining())
                    readBuf.get(bytes)
                    val text = String(bytes, Charsets.UTF_8)
                    extractLocation(text)?.let(locations::add)
                }
            }
        } catch (err: Throwable) {
            Log.w(TAG, "probeInterface(nic=${nic?.nif?.name}) error: ${err.message}")
        } finally {
            runCatching { selector?.close() }
            runCatching { channel.close() }
        }
    }

    private fun extractLocation(response: String): String? {
        response.lineSequence().forEach { line ->
            val idx = line.indexOf(':')
            if (idx > 0 && line.substring(0, idx).equals("LOCATION", ignoreCase = true)) {
                val value = line.substring(idx + 1).trim()
                if (value.startsWith("http://", ignoreCase = true) ||
                    value.startsWith("https://", ignoreCase = true)
                ) {
                    return value
                }
            }
        }
        return null
    }

    private fun fetchDeviceDescription(http: OkHttpClient, location: String): DlnaDevice? {
        val xml = http.newCall(Request.Builder().url(location).build()).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body.string()
        }
        var friendlyName = ""
        var urlBase = ""
        var udn = ""
        var inService = false
        var serviceType = ""
        var controlUrl = ""
        var matchedControlUrl = ""

        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(StringReader(xml))
        }
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name.substringAfter(':').lowercase()) {
                        "service" -> {
                            inService = true
                            serviceType = ""
                            controlUrl = ""
                        }

                        "friendlyname" -> if (friendlyName.isBlank()) friendlyName = safeNextText(parser)
                        "urlbase" -> if (urlBase.isBlank()) urlBase = safeNextText(parser)
                        "udn" -> if (udn.isBlank()) udn = safeNextText(parser)
                        "servicetype" -> if (inService) serviceType = safeNextText(parser)
                        "controlurl" -> if (inService) controlUrl = safeNextText(parser)
                    }
                }

                XmlPullParser.END_TAG -> {
                    if (parser.name.substringAfter(':').equals("service", ignoreCase = true)) {
                        if (serviceType.contains("AVTransport", ignoreCase = true) && controlUrl.isNotBlank()) {
                            matchedControlUrl = controlUrl
                        }
                        inService = false
                    }
                }
            }
            event = parser.next()
        }

        if (matchedControlUrl.isBlank()) return null
        val normalizedControl = if (matchedControlUrl.startsWith("_urn:schemas-upnp-org:service:")) {
            "./$matchedControlUrl"
        } else {
            matchedControlUrl
        }
        val rawBase = urlBase.ifBlank { location }
        val baseUri = runCatching {
            val parsed = URI(rawBase)
            if (parsed.path.isNullOrEmpty() && !normalizedControl.startsWith("/")) {
                URI("$rawBase/")
            } else {
                parsed
            }
        }.getOrNull()
        val resolvedControlUrl = if (baseUri != null) {
            runCatching { baseUri.resolve(normalizedControl).toString() }
        } else {
            Result.failure(IllegalArgumentException("Invalid base URI"))
        }.getOrElse {
            @Suppress("DEPRECATION")
            URL(URL(rawBase), normalizedControl).toString()
        }
        val hostLabel = runCatching { URI(location).host }.getOrNull().orEmpty()
        return DlnaDevice(
            usn = udn.ifBlank { resolvedControlUrl },
            friendlyName = friendlyName.ifBlank { hostLabel.ifBlank { "未知投屏设备" } },
            location = location,
            avTransportControlUrl = resolvedControlUrl,
        )
    }

    private fun safeNextText(parser: XmlPullParser): String =
        runCatching { parser.nextText().trim() }.getOrDefault("")

    private data class LanInterface(
        val nif: NetworkInterface,
        val address: Inet4Address,
        val priority: Int,
    )

    companion object {
        private const val TAG = "BiliCO_DLNA"
        private const val SSDP_ADDRESS = "239.255.255.250"
        private const val SSDP_PORT = 1900

        internal fun findLanNetwork(context: Context): Network? {
            val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return null
            val networks = cm.allNetworks
            val wifi = networks.firstOrNull { net ->
                val caps = cm.getNetworkCapabilities(net) ?: return@firstOrNull false
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            }
            if (wifi != null) return wifi
            return networks.firstOrNull { net ->
                val caps = cm.getNetworkCapabilities(net) ?: return@firstOrNull false
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            }
        }

        private fun interfacePriority(name: String): Int {
            val lower = name.lowercase()
            return when {
                lower.startsWith("wlan") || lower.startsWith("ap") -> 0
                lower.startsWith("eth") || lower.startsWith("en") -> 1
                lower.startsWith("tun") || lower.startsWith("ppp") || lower.startsWith("wg") -> 9
                lower.startsWith("rmnet") || lower.startsWith("ccmni") -> 8
                else -> 3
            }
        }

        private fun lanIpv4Interfaces(): List<LanInterface> {
            val out = mutableListOf<LanInterface>()
            val interfaces = runCatching { NetworkInterface.getNetworkInterfaces()?.toList() }.getOrNull().orEmpty()
            interfaces.forEach { nif ->
                val isUp = runCatching { nif.isUp && !nif.isLoopback && !nif.isPointToPoint }.getOrDefault(false)
                if (!isUp) return@forEach
                val prio = interfacePriority(nif.name)
                if (prio >= 8) return@forEach
                nif.inetAddresses.toList().forEach { addr ->
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        out += LanInterface(nif = nif, address = addr, priority = prio)
                    }
                }
            }
            return out.sortedBy { it.priority }
        }

        fun findLanIpv4Address(preferredPeerHost: String? = null): String? {
            val peerBytes = preferredPeerHost?.let {
                runCatching { InetAddress.getByName(it) as? Inet4Address }.getOrNull()?.address
            }
            val prioritized = lanIpv4Interfaces().map { it.address }
            val fallbackCandidates = if (prioritized.isNotEmpty()) {
                prioritized
            } else {
                buildList {
                    val interfaces = runCatching { NetworkInterface.getNetworkInterfaces()?.toList() }.getOrNull().orEmpty()
                    interfaces.forEach { nif ->
                        val isUp = runCatching { nif.isUp && !nif.isLoopback && !nif.isPointToPoint }.getOrDefault(false)
                        if (!isUp) return@forEach
                        nif.inetAddresses.toList().forEach { addr ->
                            if (addr is Inet4Address && !addr.isLoopbackAddress) {
                                add(addr)
                            }
                        }
                    }
                }
            }
            if (peerBytes != null) {
                fallbackCandidates.firstOrNull { addr ->
                    val b = addr.address
                    b[0] == peerBytes[0] && b[1] == peerBytes[1] && b[2] == peerBytes[2]
                }?.let { return it.hostAddress }
                fallbackCandidates.firstOrNull { addr ->
                    val b = addr.address
                    b[0] == peerBytes[0] && b[1] == peerBytes[1]
                }?.let { return it.hostAddress }
            }
            return fallbackCandidates.firstOrNull()?.hostAddress
        }
    }
}
