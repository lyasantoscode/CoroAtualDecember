package com.application.myapplication.qlearning

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import com.application.myapplication.R

object NotificationDispatcher {

    private const val CHANNEL_ID = "context_aware_channel"
    private const val CHANNEL_NAME = "Trovya Notificações"

    // IDs fixos por tipo de notificação
    private const val ID_PERSISTENTE = 1
    private const val ID_REUNIAO = 2
    private const val ID_BRILHO = 3
    private const val ID_VOLUME = 4

    fun initNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Canal de notificações inteligentes da Trovya"
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    fun showPersistentNotification(context: Context, title: String, message: String) {
        val icon = BitmapFactory.decodeResource(context.resources, R.drawable.coroprincipal_icon)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(message)
            .setLargeIcon(icon)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(ID_PERSISTENTE, notification)
    }

    fun showBrightnessNotification(context: Context, title: String, message: String) {
        showBasicNotification(context, ID_BRILHO, title, message)
    }

    fun showVolumeNotification(context: Context, title: String, message: String) {
        showBasicNotification(context, ID_VOLUME, title, message)
    }

    private fun showBasicNotification(context: Context, id: Int, title: String, message: String) {
        val icon = BitmapFactory.decodeResource(context.resources, R.drawable.coroprincipal_icon)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(message)
            .setLargeIcon(icon)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setAutoCancel(false)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(id, notification)
    }

    fun cancelAll(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancelAll()
    }
    fun showMeetingNotificationWithActions(context: Context) {
        val icon = BitmapFactory.decodeResource(context.resources, R.drawable.cororeu_icon)

        val simIntent = Intent(context, NotificationActionReceiver::class.java).apply { action = "SIM" }
        val naoIntent = Intent(context, NotificationActionReceiver::class.java).apply { action = "NAO" }

        val simPendingIntent = PendingIntent.getBroadcast(context, 0, simIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val naoPendingIntent = PendingIntent.getBroadcast(context, 1, naoIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Pronto para a reunião?")
            .setContentText("Deseja ativar o modo silencioso?")
            .setLargeIcon(icon)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .addAction(R.drawable.ic_check, "Sim", simPendingIntent)
            .addAction(R.drawable.ic_close, "Não", naoPendingIntent)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(2, notification)
    }

}
