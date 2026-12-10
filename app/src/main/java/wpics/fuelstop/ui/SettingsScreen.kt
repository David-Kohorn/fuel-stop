/**
 * David Kohorn
 */
package wpics.fuelstop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import wpics.fuelstop.viewmodel.SettingsViewModel

private const val SLIDER_STEP_MILES = 0.5f

@Composable
fun SettingsScreen(viewModel: SettingsViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        SettingRow("Dark theme", uiState.darkTheme, viewModel::setDarkTheme)
        SettingRow("EV charging stations", uiState.evMode, viewModel::setEvMode)
        SettingRow(
            label = "Keep tracking direction in background",
            checked = uiState.backgroundTracking,
            onCheckedChange = viewModel::setBackgroundTracking,
            description = "Keeps working out which way you're heading while the app is closed, " +
                    "so stations appear quickly when you come back. Stops by itself after " +
                    "1 minute without moving."
        )

        MilesSliderSetting(
            label = "Look-ahead distance",
            description = "How far in front of you the recommendation zone is centered.",
            savedValue = uiState.lookAheadMiles,
            range = SettingsViewModel.LOOK_AHEAD_RANGE_MILES,
            onValueSaved = viewModel::setLookAheadMiles
        )
        MilesSliderSetting(
            label = "Zone radius",
            description = "How far around the zone center to look for stations.",
            savedValue = uiState.radiusMiles,
            range = SettingsViewModel.RADIUS_RANGE_MILES,
            onValueSaved = viewModel::setRadiusMiles
        )
    }
}

@Composable
private fun SettingRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    description: String? = null
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(label)
            if (description != null) {
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/**
 * A slider in half-mile steps. The thumb follows the finger using local state and the value
 * is only saved when the drag ends, so dragging doesn't trigger a new station search per step.
 */
@Composable
private fun MilesSliderSetting(
    label: String,
    description: String,
    savedValue: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueSaved: (Float) -> Unit
) {
    // Restarts from the saved value whenever it changes.
    var sliderValue by remember(savedValue) { mutableFloatStateOf(savedValue) }
    val steps = ((range.endInclusive - range.start) / SLIDER_STEP_MILES).toInt() - 1

    Column(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label)
            Text(formatMiles(sliderValue), style = MaterialTheme.typography.titleMedium)
        }
        Text(
            description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Slider(
            value = sliderValue,
            onValueChange = { sliderValue = it },
            onValueChangeFinished = { onValueSaved(sliderValue) },
            valueRange = range,
            steps = steps
        )
    }
}

private fun formatMiles(miles: Float): String =
    if (miles == 1f) "1 mile" else "%.1f miles".format(miles)