/**
 * David Kohorn
 */
package wpics.fuelstop.model.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import wpics.fuelstop.BuildConfig
import wpics.fuelstop.model.location.HeadingTracker
import wpics.fuelstop.model.location.LocationFix
import wpics.fuelstop.util.AppVisibility
import wpics.fuelstop.util.FuelStopApplication
import wpics.fuelstop.util.TrackingNotification

/**
 * Foreground service that keeps the location and heading tracker running while the app is
 * not on screen, so the heading is ready the moment the user comes back.
 *
 * It only keeps the heading current. Station searches stay in the app's screen, so
 * background tracking makes no API calls.
 *
 * It stops itself when the user hasn't moved significantly for [MovementIdleMonitor]'s idle
 * time (1 minute) while the app is in the background, and then posts a notification saying so
 * (if the user allowed notifications).
 *
 * Android only allows a location foreground service to be started while the app is visible,
 * so use [start] from the activity, never from the background.
 */
class HeadingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val idleMonitor = MovementIdleMonitor()
    private var tracker: HeadingTracker? = null
    private var lastFix: LocationFix? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Already running: a second start request changes nothing.
        if (tracker != null) return START_NOT_STICKY

        // Must be called quickly after startForegroundService(). It fails if the app is not
        // allowed to start a location service right now (for example it isn't visible);
        // in that case there is nothing to do but give up quietly.
        try {
            startForeground(
                TrackingNotification.NOTIFICATION_ID,
                TrackingNotification.build(this),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }

        // Tracking is running again, so an old "tracking stopped" alert no longer applies.
        TrackingNotification.cancelStopped(this)

        val headingTracker = (application as FuelStopApplication).container.headingTracker
        tracker = headingTracker
        headingTracker.acquire(this)

        idleMonitor.reset(SystemClock.elapsedRealtime())

        // Feed new locations to the idle monitor.
        scope.launch {
            headingTracker.state.collect { state ->
                val fix = state.fix
                if (fix != null && fix !== lastFix) {
                    lastFix = fix
                    idleMonitor.onFix(fix.coordinate, SystemClock.elapsedRealtime())
                }
            }
        }

        // Check on a timer, not only when a location arrives: a parked phone may get no
        // location updates at all.
        scope.launch {
            var lastLoggedVersion = headingTracker.state.value.version
            while (isActive) {
                delay(IDLE_CHECK_INTERVAL_MILLIS)
                val now = SystemClock.elapsedRealtime()
                if (BuildConfig.DEBUG) {
                    lastLoggedVersion = logSensorActivity(headingTracker, lastLoggedVersion)
                }
                if (AppVisibility.isVisible.value) {
                    // Sitting in the app doesn't count as being idle.
                    idleMonitor.reset(now)
                } else if (idleMonitor.isIdle(now)) {
                    TrackingNotification.showStopped(this@HeadingService)
                    stopSelf()
                    return@launch
                }
            }
        }

        // If the system kills the service, don't bring it back: a restart from the
        // background would not be allowed to use location anyway.
        return START_NOT_STICKY
    }

    /**
     * Debug builds only. Every tick, logs how many location fixes and compass readings arrived
     * since the last tick and whether the screen is on. Use it to check whether the sensors
     * keep delivering with the screen off:  adb logcat -s HeadingService
     * Returns the tracker's current update counter for the next tick.
     */
    private fun logSensorActivity(tracker: HeadingTracker, lastVersion: Long): Long {
        val state = tracker.state.value
        val screenOn = getSystemService(PowerManager::class.java).isInteractive
        Log.d(
            TAG,
            "screenOn=$screenOn appVisible=${AppVisibility.isVisible.value} " +
                    "updatesInLastTick=${state.version - lastVersion} " +
                    "heading=${state.heading?.degrees} source=${state.heading?.source}"
        )
        return state.version
    }

    override fun onDestroy() {
        scope.cancel()
        tracker?.release(this)
        tracker = null
        super.onDestroy()
    }

    companion object {
        private const val IDLE_CHECK_INTERVAL_MILLIS = 10_000L
        private const val TAG = "HeadingService"

        /**
         * Starts the service. Call only while the app is visible. Returns false if Android
         * refused (the app keeps working, just without background tracking).
         */
        fun start(context: Context): Boolean = try {
            context.applicationContext.startForegroundService(
                Intent(context.applicationContext, HeadingService::class.java)
            )
            true
        } catch (_: Exception) {
            false
        }

        fun stop(context: Context) {
            context.applicationContext.stopService(
                Intent(context.applicationContext, HeadingService::class.java)
            )
        }
    }
}