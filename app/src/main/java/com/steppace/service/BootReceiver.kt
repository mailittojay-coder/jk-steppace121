package com.steppace.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.steppace.StepPaceApp

/** Restarts tracking after a reboot or an app update, honouring the user's settings. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? StepPaceApp ?: return
        val settings = app.settingsRepo.settings.value
        if (!settings.trackingEnabled) return

        val shouldStart = when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> settings.startOnBoot
            Intent.ACTION_MY_PACKAGE_REPLACED -> true
            else -> false
        }
        if (shouldStart && hasActivityPermission(context)) StepService.start(context)
    }
}
