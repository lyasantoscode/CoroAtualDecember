package com.application.myapplication.qlearning

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import com.application.myapplication.util.BrightnessUtils

class BrightnessActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            "com.application.myapplication.ACTION_REDUCE_BRIGHTNESS" -> {
                handleBrightnessChange(context, 77) // 30% de 255
            }
            "com.application.myapplication.ACTION_MANUAL_ADJUST" -> {
                val brightness = intent.getIntExtra("brightness", -1)
                if (brightness in 0..255) {
                    handleBrightnessChange(context, brightness, "USER")
                }
            }
        }
    }

    private fun handleBrightnessChange(context: Context, value: Int, source: String = "SYSTEM") {
        try {
            if (Settings.System.canWrite(context)) {
                BrightnessUtils.setBrightness(context, value, source)
                Toast.makeText(context, "Brilho ajustado para ${(value/255f*100).toInt()}%",
                    Toast.LENGTH_SHORT).show()
            } else {
                requestPermission(context)
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Erro: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun requestPermission(context: Context) {
        Toast.makeText(context,
            "Permissão para alterar configurações necessária",
            Toast.LENGTH_LONG).show()

        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(this)
        }
    }
}