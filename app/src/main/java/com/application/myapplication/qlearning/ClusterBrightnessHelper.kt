package com.application.myapplication.qlearning

import android.content.Context
import android.util.Log

object ClusterBrightnessHelper {

    fun calcularMediaPonderadaBrilho(context: Context, cluster: String): Int? {
        val sharedPrefs = context.getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
        val prefix = "Cluster_${cluster}_Historico_"

        val valores = mutableListOf<Pair<Int, Int>>() // (brilho, contagem)

        sharedPrefs.all.forEach { (key, value) ->
            if (key.startsWith(prefix) && value is Int) {
                val brilho = key.removePrefix(prefix).toIntOrNull()
                if (brilho != null) {
                    valores.add(brilho to value)
                }
            }
        }

        if (valores.isEmpty()) return null

        val somaPesos = valores.sumOf { it.second }
        val somaPonderada = valores.sumOf { it.first * it.second }

        val media = somaPonderada / somaPesos
        Log.d("ClusterBrightnessHelper", "📊 Média ponderada para $cluster: $media")
        return media
    }

    fun registrarBrilhoParaCluster(context: Context, cluster: String, brilho: Int) {
        val sharedPrefs = context.getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
        val key = "Cluster_${cluster}_Historico_$brilho"
        val atual = sharedPrefs.getInt(key, 0)
        sharedPrefs.edit().putInt(key, atual + 1).apply()
        Log.d("ClusterBrightnessHelper", "📝 Registro: $brilho em $cluster (total agora: ${atual + 1})")
    }
}
