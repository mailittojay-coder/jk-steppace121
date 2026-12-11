package com.steppace.service

import android.content.Context
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper

/** Short sounds for daily-goal milestones. Stays quiet when the phone is on silent or vibrate. */
object Sounds {

    fun playMilestone(context: Context, percent: Int) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        try {
            if (percent >= 100) {
                // Goal reached: the phone's own notification sound.
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                RingtoneManager.getRingtone(context.applicationContext, uri)?.play()
            } else {
                // Halfway: a short confirmation beep.
                val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
                tone.startTone(ToneGenerator.TONE_PROP_ACK, 350)
                Handler(Looper.getMainLooper()).postDelayed({ tone.release() }, 1_000L)
            }
        } catch (e: RuntimeException) {
            // No audio output available; the notification still appears.
        }
    }
}
