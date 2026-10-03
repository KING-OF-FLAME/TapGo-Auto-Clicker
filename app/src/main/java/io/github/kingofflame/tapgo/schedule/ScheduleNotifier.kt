package io.github.kingofflame.tapgo.schedule

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.github.kingofflame.tapgo.MainActivity
import io.github.kingofflame.tapgo.R

/**
 * Tells the user when a scheduled run could not start (locked phone, service off…). Posting is
 * optional: without the notification permission the reason is still kept in Run history.
 */
object ScheduleNotifier {
    private const val CHANNEL = "scheduled_runs"

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun notifySkipped(context: Context, workflowName: String, reason: String) {
        if (!canPost(context)) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Scheduled runs", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Tells you when a scheduled workflow could not start."
            },
        )
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_overlay_play)
            .setContentTitle("Scheduled run skipped: $workflowName")
            .setContentText(reason)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reason))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(workflowName.hashCode(), notification)
        } catch (e: SecurityException) {
            // Permission revoked between the check and the post; history still has the reason.
        }
    }
}
