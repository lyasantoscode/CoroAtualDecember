package com.application.myapplication.qlearning

import android.util.Log
import kotlin.math.roundToInt

object LightLevelConfig {
    const val DEFAULT_LIGHT_LEVEL = 50
    const val MAX_LIGHT_LEVEL = 100000
    val CLUSTERS = mapOf(
        "Muito_Escuro" to 0..10,
        "Escuro" to 11..50,
        "Suavemente_Iluminado" to 51..300,
        "Moderado" to 301..1000,
        "Claro" to 1001..3000,
        "Muito_Claro" to 3001..10000,
        "Extremamente_Claro" to 10001..Int.MAX_VALUE
    )
}

fun Float.toSafeLightLevel(): Int {
    return when {
        this.isNaN() || this.isInfinite() -> {
            Log.w("LightLevel", "Valor inválido (NaN/Infinito), usando padrão ${LightLevelConfig.DEFAULT_LIGHT_LEVEL}")
            LightLevelConfig.DEFAULT_LIGHT_LEVEL
        }
        this < 0 -> 0
        this > LightLevelConfig.MAX_LIGHT_LEVEL -> LightLevelConfig.MAX_LIGHT_LEVEL
        else -> this.roundToInt()
    }
}

fun Double.toSafeLightLevel() = this.toFloat().toSafeLightLevel()
fun Int.toSafeLightLevel() = this.toFloat().toSafeLightLevel()

fun Float.getLightCluster(): String {
    return LightLevelConfig.CLUSTERS.entries.firstOrNull { (_, range) ->
        this.toInt() in range
    }?.key ?: run {
        Log.w("LightLevel", "Valor fora dos clusters: $this, usando 'Moderado' como fallback")
        "Moderado"
    }
}

fun Double.getLightCluster() = this.toFloat().getLightCluster()
fun Int.getLightCluster() = this.toFloat().getLightCluster()