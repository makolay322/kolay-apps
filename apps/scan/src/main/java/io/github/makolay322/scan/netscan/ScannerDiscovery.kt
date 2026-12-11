package io.github.makolay322.scan.netscan

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.Inet4Address
import java.net.InetAddress
import java.nio.charset.StandardCharsets
import java.util.ArrayDeque
import java.util.Locale

/**
 * mDNS discovery for eSCL scanners (`_uscan._tcp`, `_uscans._tcp`) via Android's [NsdManager].
 * Requires no extra permissions or multicast lock. Filters strictly to [LanAddress.isLan].
 */
class ScannerDiscovery(context: Context) {
    private val nsd = context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _devices = MutableStateFlow<List<ScannerDevice>>(emptyList())
    val devices: StateFlow<List<ScannerDevice>> = _devices.asStateFlow()

    private val found = mutableListOf<ScannerDevice>()
    private val services = HashMap<String, String>()
    private val queue = ArrayDeque<NsdServiceInfo>()
    private val listeners = mutableListOf<NsdManager.DiscoveryListener>()
    private var running = false
    private var resolving = false
    private var gen = 0

    fun start() {
        val mgr = nsd ?: return
        if (running) return
        running = true
        val g = ++gen
        for (type in SERVICE_TYPES) {
            val listener = object : NsdManager.DiscoveryListener {
                override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) = Unit
                override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) = Unit
                override fun onDiscoveryStarted(serviceType: String?) = Unit
                override fun onDiscoveryStopped(serviceType: String?) = Unit
                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    mainHandler.post {
                        if (g == gen) {
                            queue.add(serviceInfo)
                            pump()
                        }
                    }
                }
                override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                    mainHandler.post {
                        if (g == gen) onLost(serviceInfo)
                    }
                }
            }
            runCatching {
                mgr.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
                listeners.add(listener)
            }
        }
    }

    fun stop() {
        if (!running) return
        running = false
        gen++
        val mgr = nsd
        for (l in listeners) {
            runCatching { mgr?.stopServiceDiscovery(l) }
        }
        listeners.clear()
        queue.clear()
        resolving = false
    }

    @Suppress("DEPRECATION")
    private fun pump() {
        val mgr = nsd ?: return
        if (resolving || !running || queue.isEmpty()) return
        resolving = true
        val si = queue.poll() ?: run { resolving = false; return }
        val g = gen
        try {
            mgr.resolveService(si, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) {
                    mainHandler.post {
                        if (g != gen) return@post
                        resolving = false
                        if (errorCode == NsdManager.FAILURE_ALREADY_ACTIVE) {
                            mainHandler.postDelayed({
                                if (g == gen) {
                                    queue.add(si)
                                    pump()
                                }
                            }, 400L)
                        } else {
                            pump()
                        }
                    }
                }

                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                    mainHandler.post {
                        if (g != gen) return@post
                        resolving = false
                        merge(serviceInfo)
                        pump()
                    }
                }
            })
        } catch (_: RuntimeException) {
            resolving = false
        }
    }

    private fun serviceId(si: NsdServiceInfo): String {
        val t = si.serviceType.orEmpty()
        return (if ("_uscans" in t) "s/" else "/") + si.serviceName
    }

    private fun merge(si: NsdServiceInfo) {
        val addr = resolveAddr(si) ?: return
        if (!LanAddress.isLan(addr) || si.port <= 0) return
        val txt = si.attributes
        val uuid = txtValue(txt, "UUID")
        val ty = txtValue(txt, "ty")
        val rs = txtValue(txt, "rs")
        val key = if (!uuid.isNullOrBlank()) {
            "uuid:${uuid.lowercase(Locale.ROOT).removePrefix("urn:uuid:")}"
        } else {
            "nsd:${si.serviceName}"
        }
        val sid = serviceId(si)
        val isTls = sid.startsWith("s/")
        val idx = found.indexOfFirst { it.key == key }
        val existing = if (idx >= 0) found[idx] else null
        val updated = ScannerDevice(
            key = key,
            name = ty?.takeIf { it.isNotBlank() } ?: si.serviceName ?: addr.hostAddress.orEmpty(),
            host = addr.hostAddress ?: return,
            httpPort = if (!isTls) si.port else (existing?.httpPort ?: 0),
            httpsPort = if (isTls) si.port else (existing?.httpsPort ?: 0),
            rs = ScannerDevice.cleanRs(rs),
            manual = false,
        )
        if (idx >= 0) found[idx] = updated else found.add(updated)
        services[sid] = key
        _devices.value = found.toList()
    }

    private fun onLost(si: NsdServiceInfo) {
        val key = services.remove(serviceId(si)) ?: return
        if (services.containsValue(key)) return
        found.removeAll { it.key == key }
        _devices.value = found.toList()
    }

    @Suppress("DEPRECATION")
    private fun resolveAddr(si: NsdServiceInfo): InetAddress? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            var v6: InetAddress? = null
            for (a in si.hostAddresses) {
                if (!LanAddress.isLan(a)) continue
                if (a is Inet4Address) return a
                if (v6 == null) v6 = a
            }
            return v6
        }
        return si.host
    }

    private fun txtValue(attrs: Map<String, ByteArray>?, key: String): String? {
        if (attrs == null) return null
        for ((k, v) in attrs) {
            if (k.equals(key, ignoreCase = true)) {
                return v?.let { String(it, StandardCharsets.UTF_8).trim() }.orEmpty()
            }
        }
        return null
    }

    companion object {
        private val SERVICE_TYPES = arrayOf("_uscan._tcp", "_uscans._tcp")
    }
}
