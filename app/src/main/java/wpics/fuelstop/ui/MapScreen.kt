/**
 * David Kohorn
 */
package wpics.fuelstop.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.Dash
import com.google.android.gms.maps.model.Gap
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.CameraMoveStartedReason
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberMarkerState
import wpics.fuelstop.model.station.OpenStatus
import wpics.fuelstop.util.LOCATION_PERMISSIONS
import wpics.fuelstop.util.hasLocationPermission
import wpics.fuelstop.viewmodel.MapViewModel
import wpics.fuelstop.viewmodel.RecommendedStation

@Composable
fun MapScreen(
    viewModel: MapViewModel,
    onViewDetails: (RecommendedStation) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var permissionGranted by remember { mutableStateOf(context.hasLocationPermission()) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        permissionGranted = permissions.values.any { it }
        viewModel.onLocationPermissionResult(permissionGranted)
    }

    // Ask the first time the Map page opens.
    LaunchedEffect(Unit) {
        if (context.hasLocationPermission()) {
            permissionGranted = true
            viewModel.onLocationPermissionResult(true)
        } else {
            permissionLauncher.launch(LOCATION_PERMISSIONS)
        }
    }

    // Only track location while the screen is visible.
    LifecycleStartEffect(permissionGranted) {
        if (permissionGranted) viewModel.startLocationUpdates()
        onStopOrDispose { viewModel.stopLocationUpdates() }
    }

    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(LatLng(39.8283, -98.5795), 3.5f)
    }

    // Follow the user until they pan the map themselves; the button turns it back on.
    var followUser by remember { mutableStateOf(true) }
    var hasCentered by remember { mutableStateOf(false) }

    LaunchedEffect(cameraPositionState.isMoving) {
        if (cameraPositionState.isMoving &&
            cameraPositionState.cameraMoveStartedReason == CameraMoveStartedReason.GESTURE
        ) {
            followUser = false
        }
    }

    LaunchedEffect(uiState.currentLocation, followUser) {
        val location = uiState.currentLocation ?: return@LaunchedEffect
        if (!followUser) return@LaunchedEffect

        val target = LatLng(location.latitude, location.longitude)
        val update = if (hasCentered) {
            CameraUpdateFactory.newLatLng(target)
        } else {
            CameraUpdateFactory.newLatLngZoom(target, 13f)
        }
        hasCentered = true
        cameraPositionState.animate(update, 700)
    }

    val pathColor = MaterialTheme.colorScheme.primary

    Box(modifier = Modifier.fillMaxSize()) {
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = cameraPositionState,
            properties = MapProperties(isMyLocationEnabled = permissionGranted),
            uiSettings = MapUiSettings(
                myLocationButtonEnabled = false,
                zoomControlsEnabled = false,
                compassEnabled = true
            ),
            onMapClick = { viewModel.selectStation(null) }
        ) {
            // The recommendation zone: only stations inside this circle (and ahead of you) are shown.
            uiState.searchArea?.let { area ->
                Circle(
                    center = LatLng(area.center.latitude, area.center.longitude),
                    radius = area.radiusMeters,
                    fillColor = pathColor.copy(alpha = 0.12f),
                    strokeColor = pathColor.copy(alpha = 0.6f),
                    strokeWidth = 3f
                )
            }

            // Where we think the user is heading.
            if (uiState.projectedPath.size >= 2) {
                Polyline(
                    points = uiState.projectedPath.map { LatLng(it.latitude, it.longitude) },
                    color = pathColor,
                    width = 8f,
                    pattern = listOf(Dash(30f), Gap(20f))
                )
            }

            uiState.stations.forEach { recommended ->
                val station = recommended.station
                val lat = station.latitude
                val lng = station.longitude
                if (lat != null && lng != null) {
                    key(station.id) {
                        Marker(
                            state = rememberMarkerState(
                                key = station.id,
                                position = LatLng(lat, lng)
                            ),
                            title = station.name,
                            icon = BitmapDescriptorFactory.defaultMarker(
                                when {
                                    recommended.isSaved -> BitmapDescriptorFactory.HUE_YELLOW
                                    station.isEv -> BitmapDescriptorFactory.HUE_GREEN
                                    else -> BitmapDescriptorFactory.HUE_AZURE
                                }
                            ),
                            onClick = {
                                followUser = false
                                viewModel.selectStation(station.id)
                                true // we show our own card instead of the default info window
                            }
                        )
                    }
                }
            }
        }

        StatusCard(
            message = uiState.locationMessage,
            headingDegrees = uiState.headingDegrees,
            stationCount = uiState.stations.size,
            evMode = uiState.evMode,
            isBusy = uiState.isLoadingLocation || uiState.isSearching,
            error = uiState.searchError,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(12.dp)
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (permissionGranted) {
                    SmallFloatingActionButton(onClick = {
                        hasCentered = false
                        followUser = true
                    }) {
                        Icon(Icons.Filled.LocationOn, contentDescription = "Center on my location")
                    }
                } else {
                    Button(onClick = { permissionLauncher.launch(LOCATION_PERMISSIONS) }) {
                        Text("Enable location")
                    }
                }
            }

            uiState.selectedStation?.let { selected ->
                SelectedStationCard(
                    recommended = selected,
                    onClick = { onViewDetails(selected) }
                )
            }
        }
    }
}

@Composable
private fun StatusCard(
    message: String,
    headingDegrees: Float?,
    stationCount: Int,
    evMode: Boolean,
    isBusy: Boolean,
    error: String?,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isBusy) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(error ?: message, style = MaterialTheme.typography.bodyMedium)
                val kind = if (evMode) "chargers" else "gas stations"
                // Stations are only searched for once we know which way the user is heading.
                val summary = if (headingDegrees != null) {
                    "$stationCount $kind ahead, heading ${compassPoint(headingDegrees)}"
                } else {
                    "Waiting for your direction of travel"
                }
                Text(summary, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun SelectedStationCard(
    recommended: RecommendedStation,
    onClick: () -> Unit
) {
    val station = recommended.station
    val status = recommended.openStatus

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // fill = false lets a long name wrap instead of pushing the status off the card.
                    Text(
                        station.name,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    when (status) {
                        OpenStatus.OPEN -> Text("Open", color = OPEN_GREEN, fontWeight = FontWeight.Bold)
                        OpenStatus.CLOSED -> Text("Closed", color = CLOSED_RED, fontWeight = FontWeight.Bold)
                        OpenStatus.UNKNOWN -> Text(
                            "Not Available",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                // Same text as the Info screen: one line per fuel type, or "Not Available".
                val pricing = station.pricing?.takeIf { it.isNotBlank() }
                Text(
                    "Price",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    pricing ?: "Not Available",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (pricing != null) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            Button(onClick = onClick) { Text("More Info") }
        }
    }
}

private val OPEN_GREEN = Color(0xFF2E7D32)
private val CLOSED_RED = Color(0xFFC62828)

private fun compassPoint(degrees: Float): String {
    val points = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    return points[(((degrees + 22.5f) % 360f) / 45f).toInt()]
}
