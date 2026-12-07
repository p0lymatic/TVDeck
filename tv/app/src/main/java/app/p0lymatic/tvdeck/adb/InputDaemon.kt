package app.p0lymatic.tvdeck.adb

import android.os.SystemClock
import android.util.Base64
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyCharacterMap
import android.view.KeyEvent
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Persistent shell-privileged input injector started once via `app_process`.
 * Reads commands from stdin:
 *   k <keyCodeInt>
 *   t <base64Utf8>
 */
object InputDaemon {
    @JvmStatic
    fun main(args: Array<String>) {
        try {
            val imClass = Class.forName("android.hardware.input.InputManager")
            val imInstance = imClass.getMethod("getInstance").invoke(null)
            val injectMethod = imClass.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
            val kcm = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD)

            println("READY")
            System.out.flush()

            val reader = BufferedReader(InputStreamReader(System.`in`, Charsets.UTF_8))
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) continue
                try {
                    when {
                        line.startsWith("k ") -> {
                            val code = line.substring(2).trim().toIntOrNull() ?: continue
                            val now = SystemClock.uptimeMillis()
                            val down = KeyEvent(
                                now, now, KeyEvent.ACTION_DOWN, code, 0, 0,
                                KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD
                            )
                            val up = KeyEvent(
                                now, now, KeyEvent.ACTION_UP, code, 0, 0,
                                KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD
                            )
                            injectMethod.invoke(imInstance, down, 0)
                            injectMethod.invoke(imInstance, up, 0)
                        }
                        line.startsWith("t ") -> {
                            val b64 = line.substring(2).trim()
                            val text = String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8)
                            if (text.isEmpty()) continue
                            val events = kcm.getEvents(text.toCharArray())
                            if (events != null) {
                                for (ev in events) {
                                    injectMethod.invoke(imInstance, ev, 0)
                                }
                            } else {
                                val now = SystemClock.uptimeMillis()
                                @Suppress("DEPRECATION")
                                val multi = KeyEvent(now, text, KeyCharacterMap.VIRTUAL_KEYBOARD, 0)
                                injectMethod.invoke(imInstance, multi, 0)
                            }
                        }
                    }
                } catch (_: Throwable) {
                }
            }
        } catch (t: Throwable) {
            System.err.println("ERR:${t.message}")
            System.err.flush()
        }
    }
}
