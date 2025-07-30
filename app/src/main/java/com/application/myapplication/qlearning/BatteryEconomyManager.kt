package com.application.myapplication.qlearning

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import android.app.PendingIntent
import androidx.core.app.NotificationCompat
import android.os.PowerManager
import android.util.Log
import com.application.myapplication.util.BrightnessUtils // utilitário para lidar com brilho

class BatteryEconomyManager(private val context: Context) {

    private val BATTERY_LOW_THRESHOLD = 30
    private val BATTERY_CRITICAL_THRESHOLD = 20
    private val BRIGHTNESS_HIGH_THRESHOLD = 180
    private val NOTIFICATION_CHANNEL_ID = "battery_economy_channel"
    private val NOTIFICATION_ID = 1002
    private val BRIGHTNESS_REDUCE_NOTIFICATION_ID = 1003

    init {
        createNotificationChannel()
    }

    fun getBatteryLevel(): Int {
        val intentFilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val batteryStatus = context.registerReceiver(null, intentFilter)
        val level = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        return if (level >= 0 && scale > 0) (level * 100) / scale else -1
    }

    fun isBatterySaverOn(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            powerManager.isPowerSaveMode
        } else {
            false
        }
    }

    // Decide se deve sugerir o modo economia
    fun shouldSuggestEconomy(isInMeeting: Boolean): Boolean {
        val batteryLevel = getBatteryLevel()
        val isSaverOn = isBatterySaverOn()

        if (batteryLevel == -1) return false // erro lendo bateria
        if (isSaverOn) return false // já está em economia, não precisa sugerir

        // Regras
        if (batteryLevel <= BATTERY_CRITICAL_THRESHOLD) {
            return true // Sempre sugerir se 19% ou menos
        }

        if (batteryLevel <= BATTERY_LOW_THRESHOLD) {
            if (isInMeeting) {
                return true // Em reunião com bateria baixa, sugerir também
            }
        }

        return false
    }

    // Sugere ativar economia de bateria, mas só se ainda não estiver ativada
    fun suggestActivateEconomy() {
        if (isBatterySaverOn()) {
            Log.d("BatteryEconomyManager", "Modo economia já ativo, notificação não enviada")
            // Já está em modo economia, não manda notificação
            return
        }

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val intent = Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_low_battery)
            .setContentTitle("Ativar Economia de Bateria")
            .setContentText("Sua bateria está baixa. Ative o modo de economia para prolongar o uso.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    // Chamar depois que economia ativada para sugerir reduzir brilho
    fun checkAndSuggestBrightnessReduction() {
        val currentBrightness = BrightnessUtils.getCurrentBrightness(context)
        if (currentBrightness > BRIGHTNESS_HIGH_THRESHOLD) {
            suggestReduceBrightness()
        }
    }

    private fun suggestReduceBrightness() {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val yesIntent = Intent(context, BrightnessActionReceiver::class.java).apply {
            action = "com.application.myapplication.ACTION_REDUCE_BRIGHTNESS"
        }
        val yesPendingIntent = PendingIntent.getBroadcast(
            context,
            1,
            yesIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Economia ativa: reduzir brilho?")
            .setContentText("Seu brilho está alto. Deseja reduzir para economizar mais bateria?")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(android.R.drawable.ic_menu_manage, "Sim", yesPendingIntent)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(BRIGHTNESS_REDUCE_NOTIFICATION_ID, notification)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "Sugestões de Economia",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notificações para sugerir economia de bateria e reduzir brilho"
            }
            val notificationManager: NotificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }
}
