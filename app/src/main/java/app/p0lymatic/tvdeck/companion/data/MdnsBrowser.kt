package app.p0lymatic.tvdeck.companion.data

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.net.Inet4Address

class MdnsBrowser(context: Context) {
    private val nsd = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private var discoveryListener: NsdManager.DiscoveryListener? = null

    private val _discovered = MutableStateFlow<List<TvDevice>>(emptyList())
    val discovered: StateFlow<List<TvDevice>> = _discovered

    fun start() {
        stop()
        val mgr = nsd ?: return
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (!serviceInfo.serviceType.contains("_tvdeck._tcp")) return
                try {
                    @Suppress("DEPRECATION")
                    mgr.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(si: NsdServiceInfo, errorCode: Int) {}
                        override fun onServiceResolved(resolved: NsdServiceInfo) {
                            @Suppress("DEPRECATION")
                            val hostAddr = resolved.host?.takeIf { it is Inet4Address }?.hostAddress
                                ?: resolved.host?.hostAddress
                                ?: return
                            val port = resolved.port
                            val attrs = resolved.attributes
                            val id = attrs["id"]?.toString(Charsets.UTF_8) ?: "$hostAddr:$port"
                            val model = attrs["model"]?.toString(Charsets.UTF_8) ?: resolved.serviceName
                            val auth = attrs["auth"]?.toString(Charsets.UTF_8) == "1"
                            val dev = TvDevice(
                                id = id,
                                name = model,
                                host = hostAddr,
                                port = port,
                                authRequired = auth
                            )
                            val cur = _discovered.value.toMutableList()
                            val idx = cur.indexOfFirst { it.id == dev.id || it.host == dev.host }
                            if (idx >= 0) cur[idx] = dev else cur.add(dev)
                            _discovered.value = cur
                        }
                    })
                } catch (_: Exception) {
                }
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                _discovered.value = _discovered.value.filterNot { it.name == serviceInfo.serviceName }
            }
        }
        discoveryListener = listener
        try {
            mgr.discoverServices("_tvdeck._tcp.", NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (_: Exception) {
        }
    }

    fun stop() {
        try {
            discoveryListener?.let { nsd?.stopServiceDiscovery(it) }
        } catch (_: Exception) {
        } finally {
            discoveryListener = null
        }
    }
}
