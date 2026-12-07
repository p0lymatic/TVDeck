package app.p0lymatic.tvdeck.server

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.p0lymatic.tvdeck.core.AppContainer

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val dm = AppContainer.getDeviceManager(context)
            if (dm.isAutostartOnBoot()) {
                WebServerService.start(context)
            }
        }
    }
}
