package com.application.myapplication.qlearning

import LogHelper
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.util.Log
import androidx.core.content.ContextCompat
import com.application.myapplication.qlearning.StateBuilder.buildStateKey
import java.security.MessageDigest
import com.application.myapplication.qlearning.LocationManager as LocationStorageManager


class LocationManagerHelper(private val context: Context) : LocationListener {

    companion object {
        @Volatile
        private var instance: LocationManagerHelper? = null
        private const val DISTANCIA_MINIMA_ATUALIZACAO = 10f // 10 metros
        private const val TEMPO_MINIMO_ATUALIZACAO = 10000L // 10 segundos

        fun getInstance(context: Context): LocationManagerHelper {
            return instance ?: synchronized(this) {
                instance ?: LocationManagerHelper(context.applicationContext).also { instance = it }
            }
        }

        // Método para gerar um ID único baseado nas coordenadas
        fun generateLocationId(latitude: Double, longitude: Double): String {
            val input = "%.6f-%.6f".format(latitude, longitude)
            return try {
                val md = MessageDigest.getInstance("SHA-256")
                val hash = md.digest(input.toByteArray())
                hash.fold("") { str, it -> str + "%02x".format(it) }.take(12)
            } catch (e: Exception) {
                Log.e("LocationManager", "Erro ao gerar location ID, usando fallback", e)
                "unknown_${input.hashCode()}"
            }
        }
    }

    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    @Volatile private var ultimaLocalizacao: Location? = null
    @Volatile private var ultimaAtualizacao: Long = 0
    @Volatile private var ultimaChaveProcessada: String? = null
    @Volatile private var ultimoLocationId: String? = null
    private val logHelper = LogHelper(context)

    init {
        iniciarAtualizacaoLocalizacao()
    }

    fun iniciarAtualizacaoLocalizacao() {
        pararAtualizacaoLocalizacao()
        if (checarPermissaoLocalizacao()) {
            try {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    TEMPO_MINIMO_ATUALIZACAO,
                    DISTANCIA_MINIMA_ATUALIZACAO,
                    this
                )
                Log.d("LocationManager", "Atualizações de localização iniciadas")
            } catch (e: SecurityException) {
                Log.e("LocationManager", "Erro ao solicitar atualizações: ${e.message}")
            } catch (e: Exception) {
                Log.e("LocationManager", "Erro inesperado ao iniciar atualizações: ${e.message}")
            }
        }
    }

    fun pararAtualizacaoLocalizacao() {
        try {
            locationManager.removeUpdates(this)
            Log.d("LocationManager", "Atualizações de localização paradas")
        } catch (e: Exception) {
            Log.e("LocationManager", "Erro ao parar atualizações: ${e.message}")
        }
    }

    override fun onLocationChanged(location: Location) {
        synchronized(this) {
            try {
                val agora = System.currentTimeMillis()

                // Validação mais robusta da localização
                if (!isValidLocation(location)) {
                    Log.w("LocationManager", "Localização inválida recebida: ${location.latitude}, ${location.longitude}")
                    return
                }

                if (!localizacaoMudouSignificativamente(location) &&
                    (agora - ultimaAtualizacao < TEMPO_MINIMO_ATUALIZACAO)) {
                    Log.d("LocationManager", "Atualização ignorada (mudança insignificante)")
                    return
                }

                val stateManager = StateManager(context)
                val brilhoAtual = stateManager.getBrightness()
                val volumeAtual = stateManager.getVolume()
                val ringMode = stateManager.getRingMode()
                val rawLightLevel = stateManager.getLightLevel()
                val temReuniao = UserPreferences.getBoolean("temReuniao")

                // Geração consistente do location string
                val locationStr = LocationStorageManager.getFormattedLocationId(
                    context,
                    location.latitude,
                    location.longitude
                )



                val chaveEstado = buildStateKey(
                    brightness = brilhoAtual,
                    volume = volumeAtual,
                    ringMode = ringMode,
                    rawLightLevel = rawLightLevel,
                    location = locationStr,
                    temReuniao = temReuniao,
                    context = context
                )

                if (chaveEstado == ultimaChaveProcessada) {
                    Log.d("LocationManager", "Atualização ignorada (mesma chave de estado)")
                    return
                }

                ultimaChaveProcessada = chaveEstado
                ultimaAtualizacao = agora
                ultimaLocalizacao = location

                Log.d("LocationManager", "Nova localização processada: $chaveEstado")

                if (checarPermissaoLocalizacao()) {
                    processarPreferenciasUsuario(chaveEstado, brilhoAtual, volumeAtual, rawLightLevel, agora)
                } else {
                    Log.d("LocationManager", "Sem permissão de localização, ignorando processamento de preferências")
                }
            } catch (e: Exception) {
                Log.e("LocationManager", "Erro inesperado em onLocationChanged: ${e.message}")
            }
        }
    }

    private fun isValidLocation(location: Location): Boolean {
        if (location.latitude == 0.0 && location.longitude == 0.0) return false
        return location.latitude in -90.0..90.0 && location.longitude in -180.0..180.0
    }

    private fun processarPreferenciasUsuario(chaveEstado: String, brilhoAtual: Int, volumeAtual: Int,
                                             rawLightLevel: Int, timestamp: Long) {
        try {
            val preferenciaVolume = UserPreferences.getPreference(chaveEstado, "Ajustar_Volume")
            val preferenciaBrilho = UserPreferences.getPreference(chaveEstado, "Ajustar_Brilho")

            if (preferenciaVolume == null || preferenciaVolume != volumeAtual) {
                UserPreferences.savePreference(chaveEstado, "Ajustar_Volume", volumeAtual)
                Log.d("LocationManager", "Preferência de volume salva: $volumeAtual em $chaveEstado")
            }

            if (preferenciaBrilho == null || preferenciaBrilho != brilhoAtual) {
                UserPreferences.savePreference(chaveEstado, "Ajustar_Brilho", brilhoAtual)
                Log.d("LocationManager", "Preferência de brilho salva: $brilhoAtual em $chaveEstado")
            }

            val volumeSalvo = preferenciaVolume?.toString() ?: "N/A"
            val brilhoSalvo = preferenciaBrilho?.toString() ?: "N/A"
            val acaoDetalhada = if (preferenciaVolume != null || preferenciaBrilho != null) {
                "Ajustou Volume: $volumeSalvo, Brilho: $brilhoSalvo"
            } else {
                "Não houve ajuste"
            }

            logHelper.salvarLog(
                timestamp,
                chaveEstado,
                rawLightLevel.toFloat(),
                brilhoAtual,
                volumeAtual,
                acaoDetalhada,
                0.5f,
                chaveEstado,
                volumeSalvo,
                brilhoSalvo
            )
        } catch (e: Exception) {
            Log.e("LocationManager", "Erro ao processar preferências: ${e.message}")
        }
    }

    private fun localizacaoMudouSignificativamente(novaLocation: Location): Boolean {
        return ultimaLocalizacao?.let { ultima ->
            novaLocation.distanceTo(ultima) > DISTANCIA_MINIMA_ATUALIZACAO
        } ?: true
    }

    private fun checarPermissaoLocalizacao(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
    }

    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
        Log.d("LocationManager", "Status do provedor $provider mudou para $status")
    }

    override fun onProviderEnabled(provider: String) {
        Log.d("LocationManager", "Provedor $provider habilitado")
        iniciarAtualizacaoLocalizacao()
    }

    override fun onProviderDisabled(provider: String) {
        Log.d("LocationManager", "Provedor $provider desabilitado")
        pararAtualizacaoLocalizacao()
    }

    @Synchronized
    fun getLastKnownLocation(): Location? {
        return ultimaLocalizacao
    }

    @Synchronized
    fun getLastLocationId(): String? {
        return ultimoLocationId
    }
}