package com.application.myapplication.qlearning

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.FileReader
import java.io.FileWriter

object LocationManager {
    private const val LOCATION_FILE = "locations.json"
    private val locationCache = mutableMapOf<Pair<Double, Double>, Int>()

    // Método principal público para obter o ID formatado
    fun getFormattedLocationId(context: Context, latitude: Double, longitude: Double): String {
        return "Location_${getOrCreateLocationId(context, latitude, longitude)}"
    }

    // Método privado para a lógica de obtenção/criação do ID
    private fun getOrCreateLocationId(context: Context, latitude: Double, longitude: Double): Int {
        val key = latitude to longitude

        // Verifica no cache primeiro
        locationCache[key]?.let { return it }

        // Se não estiver no cache, verifica no arquivo
        val locations = loadLocations(context)
        locations.find { it.latitude == latitude && it.longitude == longitude }?.let {
            locationCache[key] = it.id
            return it.id
        }

        // Se não existir, cria nova localização
        return addNewLocation(context, latitude, longitude).also {
            locationCache[key] = it
        }
    }

    fun getLocationId(context: Context, latitude: Double, longitude: Double): Int {
        return getOrCreateLocationId(context, latitude, longitude)
    }

    private fun loadLocations(context: Context): List<LocationData> {
        return try {
            val file = File(context.filesDir, LOCATION_FILE)
            if (file.exists()) {
                FileReader(file).use { reader ->
                    Gson().fromJson(reader, object : TypeToken<List<LocationData>>() {}.type)
                        ?: emptyList()
                }
            } else {
                emptyList()
            }
        } catch (e: Exception) {
            Log.e("LocationManager", "Erro ao carregar locais", e)
            emptyList()
        }
    }

    private fun addNewLocation(context: Context, latitude: Double, longitude: Double): Int {
        val locations = loadLocations(context).toMutableList()
        val newId = (locations.maxOfOrNull { it.id } ?: 0) + 1
        locations.add(LocationData(latitude, longitude, newId))

        try {
            File(context.filesDir, LOCATION_FILE).writer().use { writer ->
                Gson().toJson(locations, writer)
            }
        } catch (e: Exception) {
            Log.e("LocationManager", "Erro ao salvar locais", e)
        }

        return newId
    }

    private data class LocationData(
        val latitude: Double,
        val longitude: Double,
        val id: Int
    )
}