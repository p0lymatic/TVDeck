package app.p0lymatic.tvdeck.core

import android.content.Context
import app.p0lymatic.tvdeck.adb.LocalAdbClient

object AppContainer {
    @Volatile
    private var manager: DeviceManager? = null

    fun getDeviceManager(context: Context): DeviceManager {
        return manager ?: synchronized(this) {
            manager ?: DeviceManager(
                context.applicationContext,
                LocalAdbClient(context.applicationContext.filesDir)
            ).also { manager = it }
        }
    }
}
