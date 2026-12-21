package app.ploop

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

/** Polar connects by scanning for the device id, so both permissions are required, and the radio has to be on. */
object BluetoothAccess {
    const val DENIED = "Bluetooth permission is off. Allow Nearby devices for ploop, then try again."
    const val RADIO_OFF = "Bluetooth is off. Turn it on to reach the Loop."

    val permissions = arrayOf(
        Manifest.permission.BLUETOOTH_SCAN,
        Manifest.permission.BLUETOOTH_CONNECT,
    )

    fun granted(context: Context): Boolean = permissions.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    fun radioOn(context: Context): Boolean =
        context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
}
