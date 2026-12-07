package app.p0lymatic.tvdeck.server

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import app.p0lymatic.tvdeck.core.DeviceManager

class NsdAdvertiser(
    private val context: Context,
    private val dm: DeviceManager
) {
    private var nsdManager: NsdManager? = null
    private var listener: NsdManager.RegistrationListener? = null

    fun start(port: Int) {
        stop()
        try {
            val mgr = context.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
            nsdManager = mgr
            val info = NsdServiceInfo().apply {
                serviceName = "TVDeck"
                serviceType = "_tvdeck._tcp."
                setPort(port)
                setAttribute("id", dm.getDeviceId())
                setAttribute("model", Build.MODEL)
                setAttribute("api", "1")
                setAttribute("auth", if (dm.getPreferences().authRequired) "1" else "0")
            }
            val regListener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {}
                override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
                override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            }
            listener = regListener
            mgr.registerService(info, NsdManager.PROTOCOL_DNS_SD, regListener)
        } catch (_: Exception) {
        }
    }

    fun stop() {
        try {
            val l = listener
            if (l != null) {
                nsdManager?.unregisterService(l)
            }
        } catch (_: Exception) {
        } finally {
            listener = null
        }
    }
}
