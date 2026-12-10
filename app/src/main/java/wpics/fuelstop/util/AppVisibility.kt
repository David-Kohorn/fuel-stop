/**
 * David Kohorn
 */
package wpics.fuelstop.util

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether the app is on screen right now. The activity sets it; the background service reads
 * it, because its "no movement" timer only counts while the app is NOT on screen.
 */
object AppVisibility {
    private val _isVisible = MutableStateFlow(false)
    val isVisible: StateFlow<Boolean> = _isVisible.asStateFlow()

    fun set(visible: Boolean) {
        _isVisible.value = visible
    }
}
