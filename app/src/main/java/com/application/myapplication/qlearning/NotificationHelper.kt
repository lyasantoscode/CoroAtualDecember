package com.application.myapplication.qlearning

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.application.myapplication.R

object NotificationHelper {

    private const val CHANNEL_ID = "context_service_channel"
    private const val CHANNEL_NAME = "Trovya Context Awareness"

    fun createPersistentNotification(context: Context): Notification {
        // Criação do canal (requerido no Android 8+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_MIN // 🔇 Importância mínima para ser discreta
            ).apply {
                description = "Notificação para manter o serviço de contexto ativo"
                setShowBadge(false)
                enableVibration(false)
                enableLights(false)
                setSound(null, null)
            }

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle("Trovya está ativo em segundo plano")
            .setContentText("Monitorando contexto de forma inteligente 😊")
            .setSmallIcon(R.drawable.ic_notification) // Ícone discreto, você pode personalizar!
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }
    fun createMeetingNotification(context: Context): Notification {
        val channelId = "meeting_channel"
        val channelName = "Trovya Reunião"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                channelName,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Confirmação de modo silencioso antes da reunião"
                enableVibration(false)
                setSound(null, null)
            }

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }

        // Intents para SIM e NÃO
        val simIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = "SIM"
        }
        val naoIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = "NAO"
        }

        val simPendingIntent = PendingIntent.getBroadcast(context, 0, simIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val naoPendingIntent = PendingIntent.getBroadcast(context, 1, naoIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        return NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Reunião em breve")
            .setContentText("Deseja ativar o modo silencioso?")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .addAction(R.drawable.ic_check, "Sim", simPendingIntent)
            .addAction(R.drawable.ic_close, "Não", naoPendingIntent)
            .build()
    }

}