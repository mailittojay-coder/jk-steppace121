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
import com.steppace.core.Format
import com.steppace.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.text.NumberFormat
import kotlin.math.roundToInt

/**
 * Home-screen widget: today's steps, progress toward the goal, distance, calories and pace.
 * The tracking service refreshes it every few seconds while it runs; Android also refreshes it
 * on its own every 30 minutes, which covers the case where tracking is switched off.
 */
class StepWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val app = context.applicationContext as? StepPaceApp
        if (app == null) {
            appWidgetIds.forEach { manager.updateAppWidget(it, build(context)) }
            return
        }
        // The tracker loads today's saved totals asynchronously; wait briefly so a cold start
        // does not flash a zero.
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main).launch {
            try {
                withTimeoutOrNull(3_000L) { app.tracker.awaitLoaded() }
                appWidgetIds.forEach { manager.updateAppWidget(it, build(context)) }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, StepWidget::class.java))
            if (ids.isEmpty()) return
            manager.updateAppWidget(ids, build(context))
        }

        private fun build(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_step)
            val app = context.applicationContext as? StepPaceApp
            val live = app?.tracker?.live?.value
            val units = app?.settingsRepo?.settings?.value?.units ?: com.steppace.core.UnitSystem.METRIC
            val nf = NumberFormat.getIntegerInstance()

            val steps = live?.steps ?: 0
            val goal = (live?.goal ?: 8000).coerceAtLeast(1)

            views.setTextViewText(R.id.w_steps, nf.format(steps))
            views.setTextViewText(R.id.w_goal, "of ${nf.format(goal)} steps")
            views.setProgressBar(R.id.w_progress, goal, steps.coerceIn(0, goal), false)

            if (live != null) {
                views.setTextViewText(
                    R.id.w_detail,
                    "${Format.distance(live.distanceM, units)} ${Format.distanceUnit(units)} · " +
                        "${live.calories.roundToInt()} kcal",
                )
                views.setTextViewText(
                    R.id.w_pace,
                    if (live.paceSecPerKm != null) {
                        "Pace ${Format.pace(live.paceSecPerKm, units)} ${Format.paceUnit(units)}"
                    } else {
                        ""
                    },
                )
            }

            val open = PendingIntent.getActivity(
                context,
                1,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            views.setOnClickPendingIntent(R.id.w_root, open)
            return views
        }
    }
}
