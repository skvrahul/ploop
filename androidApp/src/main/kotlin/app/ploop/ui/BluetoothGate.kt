package app.ploop.ui

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import app.ploop.BluetoothAccess

internal class BluetoothGate(
    val granted: Boolean,
    val radioOn: Boolean,
    val run: (() -> Unit) -> Unit,
    val request: () -> Unit,
)

/** Runs [action] only after Nearby-devices permission is granted and Bluetooth is on, asking for each. */
@SuppressLint("MissingPermission")
@Composable
internal fun rememberBluetoothGate(onBlocked: (String) -> Unit): BluetoothGate {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(BluetoothAccess.granted(context)) }
    var radioOn by remember { mutableStateOf(BluetoothAccess.radioOn(context)) }
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                radioOn = BluetoothAccess.radioOn(context)
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { context.unregisterReceiver(receiver) }
    }
    val enable = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val action = pending
        pending = null
        radioOn = BluetoothAccess.radioOn(context)
        if (radioOn) action?.invoke() else onBlocked(BluetoothAccess.RADIO_OFF)
    }
    fun ensureRadio(action: (() -> Unit)?) {
        if (BluetoothAccess.radioOn(context)) {
            radioOn = true
            pending = null
            action?.invoke()
        } else {
            pending = action
            enable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val allowed = result.values.all { it } && BluetoothAccess.granted(context)
        granted = allowed
        if (allowed) {
            ensureRadio(pending)
        } else {
            pending = null
            onBlocked(BluetoothAccess.DENIED)
        }
    }
    fun ask(action: (() -> Unit)?) {
        if (!BluetoothAccess.granted(context)) {
            pending = action
            permission.launch(BluetoothAccess.permissions)
        } else {
            granted = true
            ensureRadio(action)
        }
    }
    return BluetoothGate(
        granted = granted,
        radioOn = radioOn,
        run = { action -> ask(action) },
        request = { ask(null) },
    )
}
