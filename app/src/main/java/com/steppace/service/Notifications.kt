package com.steppace.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.steppace.R
import com.steppace.ui.MainActivity
import java.text.NumberFormat

object Notifications {
    const val CHANNEL_TRACKING = "tracking"
    const val CHANNEL_GOAL = "goal"
    const val CHANNEL_MILESTONE = "milestone"
    const val ID_HALFWAY = 6
    const val ID_TRACKING = 1
    const val ID_GOAL = 2
    const val CHANNEL_REMINDERS = "reminders"
    const val ID_EVENING = 3
    const val ID_INACTIVE = 4
    const val ID_WEEKLY = 5

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // The old goal channel made its own sound; milestones now play one sound from the app instead.
        nm.deleteNotificationChannel(CHANNEL_GOAL)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, "Reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Evening nudges, inactivity prompts and your weekly summary"
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_TRACKING, "Step tracking", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shows your live step count while tracking runs in the background"
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_MILESTONE, "Step milestones", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Halfway and goal-reached messages. The app plays its own sound for these."
            }
        )
    }

    private fun openAppIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun tracking(context: Context, title: String, text: String, goal: Int, steps: Int): Notification =
        NotificationCompat.Builder(context, CHANNEL_TRACKING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setProgress(goal.coerceAtLeast(1), steps.coerceIn(0, goal.coerceAtLeast(1)), false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openAppIntent(context))
            .build()

    fun reminder(context: Context, id: Int, title: String, text: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val n = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .build()
        nm.notify(id, n)
    }

    fun halfway(context: Context, steps: Int, goal: Int) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val nf = NumberFormat.getIntegerInstance()
        val n = NotificationCompat.Builder(context, CHANNEL_MILESTONE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Halfway to your goal")
            .setContentText("${nf.format(steps)} of ${nf.format(goal)} steps. Keep it going.")
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .build()
        nm.notify(ID_HALFWAY, n)
    }

    fun goalReached(context: Context, steps: Int) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val n = NotificationCompat.Builder(context, CHANNEL_MILESTONE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Daily goal reached")
            .setContentText("${NumberFormat.getIntegerInstance().format(steps)} steps today. Nicely done.")
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .build()
        nm.notify(ID_GOAL, n)
    }
}
