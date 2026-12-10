/**
 * David Kohorn
 */
package wpics.fuelstop.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale
import wpics.fuelstop.model.station.Station
import wpics.fuelstop.viewmodel.InfoViewModel

@Composable
fun InfoScreen(viewModel: InfoViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val station = uiState.selectedStation
    val context = LocalContext.current

    if (station == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No station selected")
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(station.name, style = MaterialTheme.typography.headlineMedium)

        InfoRow("Address", station.address)
        InfoRow("Phone", station.phone ?: "Not Available")
        InfoRow("Hours", station.hours ?: "Not Available")
        InfoRow("Price", station.pricing ?: "Not Available")
        InfoRow("Distance", uiState.distanceMeters?.let(::formatMiles) ?: "Not Available")

        OutlinedButton(onClick = viewModel::toggleSaved, modifier = Modifier.fillMaxWidth()) {
            Icon(
                if (uiState.isSaved) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = null
            )
            Text(if (uiState.isSaved) "  Saved" else "  Save station")
        }

        // A filled button, so the main action stands out from the outlined Save button.
        val routeIntent = routeIntentFor(station)
        Button(
            onClick = {
                try {
                    routeIntent?.let { context.startActivity(it) }
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, "No map app found on this device", Toast.LENGTH_SHORT).show()
                }
            },
            enabled = routeIntent != null,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Filled.Place, contentDescription = null)
            Text("  Route to station")
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

private fun formatMiles(meters: Double): String = "%.1f mi".format(meters / 1609.344)

/**
 * An intent that opens the user's default map app on the station, using a standard geo: link
 * (labelled with the station name). The user then starts directions from that app.
 *
 * Coordinates are used when we have them, since they place the pin exactly. Otherwise the
 * address is sent as a search. Returns null if the station has neither.
 */
private fun routeIntentFor(station: Station): Intent? {
    val lat = station.latitude
    val lng = station.longitude
    val uri = if (lat != null && lng != null) {
        // Parentheses would end the label early, so they are dropped from the name.
        val label = Uri.encode(station.name.replace("(", " ").replace(")", " ").trim())
        "geo:0,0?q=" + String.format(Locale.US, "%.6f,%.6f", lat, lng) + "($label)"
    } else {
        val address = station.address.trim()
        if (address.isEmpty() || address == "Not Available") return null
        "geo:0,0?q=" + Uri.encode(address)
    }
    return Intent(Intent.ACTION_VIEW, Uri.parse(uri))
}
