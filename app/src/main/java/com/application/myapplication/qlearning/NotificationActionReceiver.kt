package com.application.myapplication.qlearning

import LogHelper
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.util.Log

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val actionExecutor = ActionExecutor(context, LogHelper(context), StateManager(context))
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        when (intent.action) {
            "SIM" -> {
                Log.d("NotificationAction", "✅ Usuário aceitou modo silencioso")
                actionExecutor.setRingMode("Silencioso")
                MeetingManager.emReuniao = true

                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                val preferredVolume = UserPreferences.getPreferredVolumeForMeeting()

                if (preferredVolume != null) {
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, preferredVolume, 0)
                } else {
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
                }

                audioManager.setStreamVolume(AudioManager.STREAM_RING, 0, 0)
                audioManager.setStreamVolume(AudioManager.STREAM_NOTIFICATION, 0, 0)

                audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT

                notificationManager.cancel(2) // 🔥 Cancela a notificação
            }

            "NAO" -> {
                Log.d("NotificationAction", "❌ Usuário recusou modo silencioso")
                MeetingManager.emReuniao = false
                notificationManager.cancel(2)
            }
        }


    }

}