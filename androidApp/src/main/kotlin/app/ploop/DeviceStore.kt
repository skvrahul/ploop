package app.ploop

import android.content.Context
import java.time.Instant

/**
 * Remembers which band ploop paired with and whether first-time setup was written from this phone.
 * Setup state decides whether an empty sync means "not set up" or "no nights yet".
 */
class DeviceStore(context: Context) {
    private val prefs = context.getSharedPreferences("ploop.device", Context.MODE_PRIVATE)

    fun setupCompletedAt(deviceId: String): String? =
        prefs.getString(setupKey(deviceId), null)?.takeIf { it.isNotBlank() }

    fun markSetupComplete(deviceId: String, at: String = Instant.now().toString()) {
        prefs.edit().putString(setupKey(deviceId), at).apply()
    }

    fun lastSyncAttemptAt(): String? = prefs.getString(LAST_ATTEMPT, null)?.takeIf { it.isNotBlank() }

    fun markSyncAttempt(at: String = Instant.now().toString()) {
        prefs.edit().putString(LAST_ATTEMPT, at).apply()
    }

    fun rememberDevice(deviceId: String, name: String) {
        prefs.edit().putString(LAST_DEVICE_ID, deviceId).putString(LAST_DEVICE_NAME, name).apply()
    }

    fun lastDeviceId(): String? = prefs.getString(LAST_DEVICE_ID, null)?.takeIf { it.isNotBlank() }

    fun lastDeviceName(): String? = prefs.getString(LAST_DEVICE_NAME, null)?.takeIf { it.isNotBlank() }

    /** The band to offer a one-tap sync for, skipping the scan. */
    fun known(): KnownLoop? {
        val id = lastDeviceId() ?: return null
        return KnownLoop(
            deviceId = id,
            name = lastDeviceName().orEmpty(),
            setupCompletedAt = setupCompletedAt(id),
        )
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    private fun setupKey(deviceId: String) = "setup.$deviceId"

    private companion object {
        const val LAST_ATTEMPT = "lastSyncAttemptAt"
        const val LAST_DEVICE_ID = "lastDeviceId"
        const val LAST_DEVICE_NAME = "lastDeviceName"
    }
}
