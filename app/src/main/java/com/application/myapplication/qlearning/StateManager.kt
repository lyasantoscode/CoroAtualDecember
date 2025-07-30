package com.application.myapplication.qlearning

import LogHelper
import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import android.util.Log
import java.util.Calendar
import kotlin.math.abs


class StateManager(private val context: Context) {

    private val lightSensorManager: LightSensorManager
    private val locationManagerHelper = LocationManagerHelper.getInstance(context)
    private var ultimoVolumeAplicado: Int? = null
    private val logHelper = LogHelper(context)
    private lateinit var qLearningAgent: QLearningAgent  // Deixamos em lateinit

    init {
        UserPreferences.init(context)

        val actionExecutor = ActionExecutor(context, logHelper, this)
        lightSensorManager = LightSensorManager(context, actionExecutor)
        lightSensorManager.register()

        // Inicialize o QLearningAgent aqui, dentro do init
        qLearningAgent = QLearningAgent.getInstance(context, this)
        StateHolder.stateManager = this
    }

    fun aplicarPreferencias(locationKey: String) {
        val volumeDesejado = UserPreferences.getPreference(locationKey, "Ajustar_Volume") ?: return
        val brilhoSalvo = UserPreferences.getPreference(locationKey, "Ajustar_Brilho")

        if (volumeDesejado != ultimoVolumeAplicado) {
            setVolumeSistema(volumeDesejado)
            ultimoVolumeAplicado = volumeDesejado
            Log.d("StateManager", "Preferência aplicada: Volume $volumeDesejado")

            val timestamp = System.currentTimeMillis()
            val luz = getLightLevel()
            val brilho = getBrightness()
            val volume = getVolume()
            val temReuniao = UserPreferences.getBooleanPreference("temReuniao")

            // Construção da chave usando StateBuilder
            val proximoEstado = StateBuilder.buildStateKey(
                brightness = brilho,
                volume = volumeDesejado, // Usando o volume desejado (novo valor)
                ringMode = getRingMode(),
                rawLightLevel = luz,
                location = getCurrentLocationId()?.toString() ?: "Desconhecido",
                temReuniao = temReuniao,
                context = context
            )

            logHelper.salvarLog(
                timestamp = timestamp,
                localizacao = proximoEstado, // Usando a chave completa como localização
                luz = luz.toFloat(),
                brilho = brilho,
                volume = volume,
                acao = "Ajustar Volume",
                recompensa = 1.0f,
                proximoEstado = proximoEstado,
                volumeSalvo = volumeDesejado.toString(),
                brilhoSalvo = brilhoSalvo?.toString() ?: "N/A"
            )
        }
    }
    private fun setVolumeSistema(volume: Int) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, volume.coerceIn(0, maxVolume), 0)
    }

    fun getLightLevel(): Int {
        return lightSensorManager.currentLightLevel.toSafeLightLevel()
    }


    fun getBrightness(): Int {
        return try {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        } catch (e: Settings.SettingNotFoundException) {
            Log.e("StateManager", "Erro ao obter brilho da tela", e)
            128
        }
    }

    fun getVolume(): Int {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
    }

    fun detectBrightnessChange(previousBrightness: Int): Boolean {
        val currentBrightness = getBrightness()
        val lightLevel = getLightLevel()

        // Aumenta a tolerância para ambientes escuros
        val threshold = if (lightLevel < 50) 10 else 5


        if (abs(currentBrightness - previousBrightness) < threshold ||
            UserPreferences.foiAjustadoAutomaticamenteRecentemente()) {
            Log.d("StateManager", "⏳ Ignorando mudança pequena ($threshold) ou automática")
            return false
        }

        // Logar status de exploração a cada 20 iterações (adicionado aqui)  //adicionado as 16:50 dia 01
        if (qLearningAgent.iterationCount % 20 == 0) {
            qLearningAgent.logExplorationStatus()
        }
        //------------------------------------------------

        val location = getCurrentLocationId()?.toString() ?: "Desconhecido"
        val isInMeeting = UserPreferences.getBooleanPreference("temReuniao")

        // Limpa preferências conflitantes
        UserPreferences.clearConflictingBrightnessPreferences(currentBrightness, lightLevel)

        // Construção da chave de estado
        val stateKey = StateBuilder.buildStateKey(
            brightness = currentBrightness,
            volume = getVolume(),
            ringMode = getRingMode(),
            rawLightLevel = lightLevel,
            location = location,
            temReuniao = isInMeeting,
            context = context
        )

//-------------------------------------adicionado as 15:04 dia 01
        // >>>>>> ADIÇÃO DO REFORÇO MANUAL <<<<<<
        if (!UserPreferences.foiAjustadoAutomaticamenteRecentemente()) {
            qLearningAgent.reinforceManualAdjustment(stateKey, currentBrightness)
            Log.d("StateManager", "💎 Reforço Q-Learning aplicado para ajuste manual de brilho")
        }
        //--------------------------------------------------------------------------------

        // Persistência reforçada em 3 níveis
        // 1. Salva no estado completo
        Log.d("DEBUG_PREF_SALVA", "📝 Salvando com state: $stateKey | Brilho: $currentBrightness")
        UserPreferences.savePreference(stateKey, "Ajustar_Brilho", currentBrightness)

        // 2. Salva no cluster de luminosidade (faixas de 50 em 50 lux)
        val lightCluster = "CLUSTER_${(lightLevel/50)*50}"
        UserPreferences.saveBrightnessForCluster(lightCluster, currentBrightness)

        // 3. Salva no nível específico de luminosidade (faixas de 10 em 10 lux)
        UserPreferences.saveBrightnessForLightLevel(lightLevel, currentBrightness)

        // Log detalhado
        Log.d("StateManager", """
    💾 SALVAMENTO REFORÇADO:
    - Brilho: $currentBrightness
    - Luz: $lightLevel lux
    - Cluster: $lightCluster
    - Local: $location
    - Reunião: $isInMeeting
    - Chave: ${stateKey.take(50)}...
    """.trimIndent())

        UserPreferences.marcarMudancaManual()
        return true
    }

    fun detectVolumeChange(previousVolume: Int): Boolean {
        val currentVolume = getVolume()

        if (UserPreferences.foiAjustadoAutomaticamenteRecentemente()) {
            Log.d("StateManager", "⚠️ Ignorando mudança automática.")
            return false
        }

        if (currentVolume != previousVolume) {
            val stateKey = StateBuilder.buildStateKey(
                brightness = getBrightness(),
                volume = currentVolume,
                ringMode = getRingMode(),
                rawLightLevel = getLightLevel(),
                location = getCurrentLocationId()?.toString() ?: "Desconhecido",
             //   temReuniao = UserPreferences.getBoolean("temReuniao"),
                temReuniao = UserPreferences.getBooleanPreference("temReuniao"),
                context = context
            )

            UserPreferences.savePreference(stateKey, "Ajustar_Volume", currentVolume)
            Log.d("StateManager", "📥 Preferência do usuário salva: Volume $currentVolume para $stateKey")
            UserPreferences.marcarMudancaManual()
            Log.d("StateManager", "📌 Marca de mudança manual confirmada")

            // >>>> AQUI você adiciona a verificação da reunião <<<<
            if (MeetingManager.emReuniao) {
                UserPreferences.setPreferredVolumeForMeeting(currentVolume)
                Log.d("StateManager", "📅 Salvando volume preferido para reunião: $currentVolume")
            }

           /* qLearningAgent.updateQTable(
                stateKey,
                "Ajustar_Volume",
                "Volume_$currentVolume",
                1.0f
            )
            qLearningAgent.saveQTable()*/  //Q-Learning aprenda também sobre mudanças manuais de volume


            return true
        }
        return false
    }

    fun getRingMode(): String {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return when (audioManager.ringerMode) {
            AudioManager.RINGER_MODE_NORMAL -> "Normal"
            AudioManager.RINGER_MODE_VIBRATE -> "Vibração"
            AudioManager.RINGER_MODE_SILENT -> "Silencioso"
            else -> "Desconhecido"
        }
    }

    fun getTimeOfDay(): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 0..6 -> "Madrugada"
            in 7..12 -> "Manhã"
            in 13..18 -> "Tarde"
            else -> "Noite"
        }
    }

    fun getCurrentLocation(): String? {
        return locationManagerHelper.getLastKnownLocation()?.let { location ->
            // Formato correto: "latitude,longitude" (sem hífens extras)
            "${location.latitude},${location.longitude}"
        }
    }

    fun getCurrentLocationId(): Int? {
        return locationManagerHelper.getLastKnownLocation()?.let { location ->
            LocationManager.getLocationId(context, location.latitude, location.longitude)
        }
    }

    fun unregisterSensors() {
        lightSensorManager.unregister()
    }

    fun isFoneConectado(): Boolean {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return audioManager.isWiredHeadsetOn || audioManager.isBluetoothA2dpOn
    }

    fun getLightLevelAsFloat(): Float {
        return getLightLevel().toFloat()
    }

}
