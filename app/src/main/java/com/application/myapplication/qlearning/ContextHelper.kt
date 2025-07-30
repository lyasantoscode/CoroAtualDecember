package com.application.myapplication.qlearning

import android.content.Context
import android.media.AudioManager
import android.os.BatteryManager
import android.os.PowerManager
import android.util.Log

object ContextHelper {

    private lateinit var context: Context


    fun init(ctx: Context) {
        context = ctx.applicationContext
    }

    fun isUserSleeping(): Boolean {
        return try {
            val powerManager = context.getSystemService(PowerManager::class.java)
            !powerManager.isInteractive
        } catch (e: Exception) {
            Log.e("ContextHelper", "Erro ao verificar estado do dispositivo", e)
            false
        }
    }


    fun isVideoPlaying(): Boolean {
        return try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audioManager.isMusicActive
        } catch (e: Exception) {
            Log.e("ContextHelper", "Erro ao verificar reprodução de mídia", e)
            false
        }
    }

    fun isInQuietLocation(): Boolean {
        val location = LocationManagerHelper.getInstance(context).getLastKnownLocation() ?: return false
        val locaisSilenciosos = listOf("biblioteca", "igreja", "hospital", "sala de estudo")
        val locationString = "${location.latitude}-${location.longitude}"
        return locaisSilenciosos.any { locationString.contains(it, ignoreCase = true) }
    }

    fun getBatteryLevel(): Int {
        return try {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        } catch (e: Exception) {
            Log.e("ContextHelper", "Erro ao obter nível de bateria", e)
            50
        }
    }
}