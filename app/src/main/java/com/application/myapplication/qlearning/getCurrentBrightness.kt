package com.application.myapplication.util

import android.content.Context
import android.provider.Settings
import android.util.Log

object BrightnessUtils {
    // [1] Adicionar o tracker de ajustes automáticos
    private var lastAutoTime = 0L
    private const val COOLDOWN_MS = 2000

    fun markAutoAdjustment() {
        lastAutoTime = System.currentTimeMillis()
        Log.d("BrightnessUtils", "✅ Marcado ajuste automático")
    }

    fun isRecentAutoAdjustment(): Boolean {
        return (System.currentTimeMillis() - lastAutoTime) < COOLDOWN_MS
    }

    fun getCurrentBrightness(context: Context): Int {
        return try {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        } catch (e: Settings.SettingNotFoundException) {
            Log.e("BrightnessUtils", "Erro ao obter brilho", e)
            128 // Valor médio padrão
        }
    }


    // [2] Nova função para ajuste seguro
    fun setBrightness(context: Context, value: Int, source: String = "SYSTEM") {
        if (source == "SYSTEM" && isRecentAutoAdjustment()) {
            Log.w("BrightnessUtils", "🚫 Ignorando ajuste automático recente")
            return
        }

        try {
            if (Settings.System.canWrite(context)) {
                if (source == "SYSTEM") markAutoAdjustment()

                // Corrigindo a chamada putInt e movendo o log para fora
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS,
                    value.coerceIn(0, 255)
                )

                Log.d("BrightnessUtils", "🌗 Brilho ajustado para $value (Fonte: $source)")
            }
        } catch (e: Exception) {
            Log.e("BrightnessUtils", "Erro ao ajustar brilho", e)
        }
    }
}