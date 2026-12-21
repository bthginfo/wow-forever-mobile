package app.gamenative.ui.screen.xserver

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.gamenative.R

/** The frame cap of the running game and what the player can change about it. A [chosen] value of 0 means no cap. */
internal class MobileFrameRate(
    val chosen: Int,
    val reducedBy: PowerSavingReason?,
    val autoPowerSaving: Boolean,
    val onChoose: (Int) -> Unit,
    val onAutoPowerSaving: (Boolean) -> Unit,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MobileFrameRateDialog(frameRate: MobileFrameRate, onDismiss: () -> Unit) {
    val display = LocalView.current.display
    val choices = remember(display, frameRate.chosen) {
        frameRateChoices(display?.refreshRatesAtCurrentResolution().orEmpty(), frameRate.chosen)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.mobile_frame_rate)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.mobile_frame_rate_hint), style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (fps in choices) {
                        FilterChip(
                            selected = fps == frameRate.chosen,
                            onClick = { frameRate.onChoose(fps) },
                            label = { Text(stringResource(R.string.mobile_frame_rate_value, fps)) },
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth().toggleable(
                        value = frameRate.autoPowerSaving,
                        role = Role.Switch,
                        onValueChange = frameRate.onAutoPowerSaving,
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        stringResource(R.string.mobile_frame_rate_auto, POWER_SAVING_FRAME_LIMIT),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Switch(checked = frameRate.autoPowerSaving, onCheckedChange = null)
                }
                frameRate.reducedBy?.let { reason ->
                    val message = when (reason) {
                        PowerSavingReason.Heat -> R.string.mobile_frame_rate_heat
                        PowerSavingReason.BatterySaver -> R.string.mobile_frame_rate_battery_saver
                    }
                    Text(
                        stringResource(message, POWER_SAVING_FRAME_LIMIT),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.ok)) } },
    )
}
