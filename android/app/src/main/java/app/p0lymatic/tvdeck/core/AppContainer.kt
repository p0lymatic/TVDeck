package app.p0lymatic.tvdeck.core

import android.content.Context
import app.p0lymatic.tvdeck.adb.LocalAdbClient

object AppContainer {
    @Volatile
    private var manager: DeviceManager? = null

    fun getDeviceManager(context: Context): DeviceManager {
        return manager ?: synchronized(this) {
            val appCtx = context.applicationContext
            manager ?: DeviceManager(
                appCtx,
                LocalAdbClient(appCtx.filesDir, appCtx.applicationInfo.sourceDir)
            ).also { manager = it }
        }
    }
}
