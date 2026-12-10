/**
 * David Kohorn
 */
package wpics.fuelstop.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import wpics.fuelstop.MainActivity
import wpics.fuelstop.R

/**
 * The app's two notifications, both about background tracking:
 *
 *  - [build]: the notification Android requires for any foreground service, kept as small and
 *    quiet as possible: lowest importance, no sound, no buttons, never updated.
 *  - [showStopped]: a one-off alert when the service stopped itself because the user hadn't
 *    moved for a while.
 *
 * Both need the notification permission. Without it, Android hides the service notification
 * from the notification shade (the running service still shows in the system's list of active
 * apps), and [showStopped] posts nothing.
 */
object TrackingNotification {
    const val NOTIFICATION_ID = 1
    private const val CHANNEL_ID = "heading_tracking"

    private const val STOPPED_NOTIFICATION_ID = 2
    private const val STOPPED_CHANNEL_ID = "tracking_stopped"

    fun build(context: Context): Notification {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.tracking_channel_name),
                NotificationManager.IMPORTANCE_MIN
            ).apply { setShowBadge(false) }
        )

        return Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_tracking)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(R.string.tracking_notification_text))
            .setCategory(Notification.CATEGORY_SERVICE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent(context))
            .build()
    }

    /**
     * Tells the user that background tracking stopped because they weren't moving. Tapping it
     * opens the app, which starts tracking again. Does nothing if the user hasn't allowed
     * notifications.
     */
    fun showStopped(context: Context) {
        if (!context.hasNotificationPermission()) return

        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                STOPPED_CHANNEL_ID,
                context.getString(R.string.tracking_stopped_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )

        val text = context.getString(R.string.tracking_stopped_text)
        val notification = Notification.Builder(context, STOPPED_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_tracking)
            .setContentTitle(context.getString(R.string.tracking_stopped_title))
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setCategory(Notification.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .build()

        try {
            manager.notify(STOPPED_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // The permission was revoked between the check and the post; nothing to do.
        }
    }

    /** Removes the "tracking stopped" alert, for example once tracking has started again. */
    fun cancelStopped(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(STOPPED_NOTIFICATION_ID)
    }

    private fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE
    )
}