package com.application.myapplication.qlearning

import android.content.Context
import android.util.Log
import com.application.myapplication.qlearning.LocationManager as LocationStorageManager


object StateBuilder {
    fun buildStateKey(
        brightness: Int,
        volume: Int,
        ringMode: String,
        rawLightLevel: Int,
        location: String,
        temReuniao: Boolean,
        context: Context
    ): String {
        // Nova discretização alinhada com o RewardSystem
        val brilhoBin = when (brightness) {
            in 0..35 -> 30
            in 36..45 -> 40
            in 46..55 -> 50
            in 56..65 -> 60
            in 66..75 -> 70
            in 76..85 -> 80
            else -> 90
        }

        val volumeBin = (volume / 10) * 10  // Mantido como estava
        val luzBin = (rawLightLevel / 10) * 10  // Pode ser ajustado conforme o RewardSystem
        val statusReuniao = if (temReuniao) "SIM" else "NAO"

        val locationPart = processLocation(location, context)

        return "$brilhoBin-$volumeBin-$ringMode-$luzBin-$locationPart-$statusReuniao"
    }

    private fun processLocation(location: String, context: Context): String {
        return when {
            location.startsWith("Location_") -> location
            location == "unknown" -> "Location_0"
            location.contains(",") -> {
                try {
                    val (latStr, lngStr) = location.split(",")
                    val lat = latStr.toDouble()
                    val lng = lngStr.toDouble()
                    LocationStorageManager.getFormattedLocationId(context, lat, lng)
                } catch (e: Exception) {
                    Log.w("StateBuilder", "Localização inválida ($location), usando fallback", e)
                    "Location_0"
                }
            }
            // Adicionando tratamento para o formato com hífen
            location.contains("-") && location.count { it == '-' } >= 2 -> {
                try {
                    // Remove hífens extras e converte para o formato correto
                    val parts = location.split("-").filter { it.isNotBlank() }
                    if (parts.size >= 2) {
                        val lat = parts[0].toDouble()
                        val lng = parts[1].toDouble()
                        LocationStorageManager.getFormattedLocationId(context, lat, lng)
                    } else {
                        "Location_0"
                    }
                } catch (e: Exception) {
                    Log.w("StateBuilder", "Falha ao processar localização com hífen ($location)", e)
                    "Location_0"
                }
            }
            else -> {
                Log.w("StateBuilder", "Formato de localização não reconhecido: $location")
                "Location_0"
            }
        }
    }
}