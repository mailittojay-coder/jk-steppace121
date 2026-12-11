package com.steppace.service

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.steppace.R
import com.steppace.StepPaceApp
import com.steppace.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.text.NumberFormat

/** Home-screen widget showing progress toward the weekly step goal. */
class WeekWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val app = context.applicationContext as? StepPaceApp
                withTimeoutOrNull(3_000L) { app?.tracker?.awaitLoaded() }
                val views = build(context)
                appWidgetIds.forEach { manager.updateAppWidget(it, views) }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, WeekWidget::class.java))
            if (ids.isEmpty()) return
            CoroutineScope(Dispatchers.Main).launch {
                manager.updateAppWidget(ids, build(context))
            }
        }

        private suspend fun build(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_week)
            val app = context.applicationContext as? StepPaceApp
            val nf = NumberFormat.getIntegerInstance()

            if (app != null) {
                val goal = app.settingsRepo.settings.value.weeklyGoal.coerceAtLeast(1)
                val steps = app.tracker.weekStepsNow()
                val remaining = (goal - steps).coerceAtLeast(0)
                views.setTextViewText(R.id.ww_steps, nf.format(steps))
                views.setTextViewText(R.id.ww_goal, "of ${nf.format(goal)} steps this week")
                views.setProgressBar(R.id.ww_progress, goal, steps.coerceIn(0, goal), false)
                views.setTextViewText(
                    R.id.ww_detail,
                    if (remaining == 0) "Weekly goal reached" else "${nf.format(remaining)} to go",
                )
            }

            val open = PendingIntent.getActivity(
                context,
                2,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            views.setOnClickPendingIntent(R.id.ww_root, open)
            return views
        }
    }
}
