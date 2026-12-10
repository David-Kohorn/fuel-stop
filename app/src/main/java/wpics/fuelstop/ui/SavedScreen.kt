/**
 * David Kohorn
 */
package wpics.fuelstop.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import wpics.fuelstop.viewmodel.SavedViewModel

@Composable
fun SavedScreen(viewModel: SavedViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        if (uiState.stations.isEmpty()) {
            Text("No saved stations yet", modifier = Modifier.padding(top = 16.dp))
        } else {
            LazyColumn {
                items(uiState.stations, key = { it.id }) { station ->
                    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Column(Modifier.padding(16.dp)) {
                            Text(station.name, style = MaterialTheme.typography.titleMedium)
                            Text(station.address)
                            TextButton(onClick = { viewModel.remove(station.id) }) {
                                Text("Remove")
                            }
                        }
                    }
                }
            }
        }
    }
}
