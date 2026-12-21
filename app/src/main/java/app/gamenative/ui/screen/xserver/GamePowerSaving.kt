package app.gamenative.ui.screen.xserver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat

/** The frame cap while Android asks apps to save power or the device is too hot. */
internal const val POWER_SAVING_FRAME_LIMIT = 30

internal enum class PowerSavingReason { BatterySaver, Heat }

/** The frame cap in effect. A lower cap the player chose stays, and no cap at all counts as a higher one. */
internal fun foregroundFrameLimit(chosenLimit: Int, saving: Boolean): Int = when {
    !saving -> chosenLimit
    chosenLimit in 1..POWER_SAVING_FRAME_LIMIT -> chosenLimit
    else -> POWER_SAVING_FRAME_LIMIT
}

/**
 * Whether heat limits the frame rate. It starts when Android throttles severely and ends only once the device has
 * cooled to light throttling, so the frame rate doesn't jump back and forth around one threshold.
 */
internal fun heatLimitsFrames(limiting: Boolean, thermalStatus: Int): Boolean =
    thermalStatus >= if (limiting) PowerManager.THERMAL_STATUS_MODERATE else PowerManager.THERMAL_STATUS_SEVERE

/** Follows Android's battery saver and thermal status. Null means that neither asks for less work. */
@Composable
internal fun rememberPowerSavingReason(context: Context): PowerSavingReason? {
    val power = remember(context) { ContextCompat.getSystemService(context, PowerManager::class.java) } ?: return null
    var batterySaver by remember(power) { mutableStateOf(power.isPowerSaveMode) }
    var hot by remember(power) { mutableStateOf(false) }

    DisposableEffect(context, power) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                batterySaver = power.isPowerSaveMode
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        batterySaver = power.isPowerSaveMode
        onDispose { context.unregisterReceiver(receiver) }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        DisposableEffect(context, power) {
            val listener = PowerManager.OnThermalStatusChangedListener { status -> hot = heatLimitsFrames(hot, status) }
            power.addThermalStatusListener(ContextCompat.getMainExecutor(context), listener)
            onDispose { power.removeThermalStatusListener(listener) }
        }
    }
    return when {
        hot -> PowerSavingReason.Heat
        batterySaver -> PowerSavingReason.BatterySaver
        else -> null
    }
}
