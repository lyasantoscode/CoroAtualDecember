package com.application.myapplication.qlearning

import LogHelper
import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import com.application.myapplication.util.BrightnessUtils
import kotlin.math.abs
import kotlin.math.roundToInt
import com.application.myapplication.qlearning.UserPreferences as GlobalPrefs

class ActionExecutor(
    private val context: Context,
    private val logHelper: LogHelper,
    private val stateManager: StateManager
) {
    private val qLearningAgent: QLearningAgent = QLearningAgent.getInstance(context, stateManager)

    companion object {
        var previousBrightnessGlobal: Int = -1
    }

    private var lastLightUpdateTime = 0L

    // Modificado para incluir source
    fun ajustarBrilho(novoBrilho: Int, source: String = "SYSTEM") {
        val brilhoAtual = getCurrentBrightness()

        if (source == "USER" && GlobalPrefs.foiAjustadoManualRecentemente()) {
            val currentState = StateBuilder.buildStateKey(
                brightness = brilhoAtual,
                volume = getCurrentVolume(),
                ringMode = stateManager.getRingMode(),
                rawLightLevel = stateManager.getLightLevel().toInt(),
                location = stateManager.getCurrentLocation() ?: "unknown",
                temReuniao = MeetingManager.emReuniao,
                context = context
            )

            qLearningAgent.reinforceManualAdjustment(currentState, novoBrilho)
            Log.d("ActionExecutor", "💎 Reforço manual aplicado para brilho $novoBrilho em $currentState")
            return
        }

        if (source == "SYSTEM" && GlobalPrefs.foiAjustadoAutomaticamenteRecentemente()) {
            Log.d("ActionExecutor", "⛔ Brilho não ajustado. Ajuste automático recente.")
            return
        }

        if (brilhoAtual == novoBrilho) {
            Log.d("ActionExecutor", "🟰 Brilho já está no valor desejado ($brilhoAtual). Ignorando.")
            return
        }

        if (abs(novoBrilho - brilhoAtual) < 5) {
            Log.d("ActionExecutor", "🔕 Diferença de brilho mínima. Ignorando ajuste.")
            return
        }

        val step = 5
        var brilhoAjustado = brilhoAtual

        val handler = Handler(Looper.getMainLooper())
        handler.postDelayed(object : Runnable {
            override fun run() {
                if (brilhoAjustado < novoBrilho) {
                    brilhoAjustado = (brilhoAjustado + step).coerceAtMost(novoBrilho)
                } else if (brilhoAjustado > novoBrilho) {
                    brilhoAjustado = (brilhoAjustado - step).coerceAtLeast(novoBrilho)
                }

                // Substituído por BrightnessUtils
                BrightnessUtils.setBrightness(context, brilhoAjustado, source)

                if (brilhoAjustado != novoBrilho) {
                    handler.postDelayed(this, 100)
                } else {
                    if (source == "SYSTEM") {
                        GlobalPrefs.marcarMudancaAutomatica()
                    }
                    previousBrightnessGlobal = brilhoAjustado
                    Log.d("ActionExecutor", "✅ Brilho final atingido: $brilhoAjustado (Fonte: $source)")
                }
            }
        }, 100)

        val estado = StateBuilder.buildStateKey(
            brightness = brilhoAtual,
            volume = getCurrentVolume(),
            ringMode = stateManager.getRingMode(),
            rawLightLevel = stateManager.getLightLevel().toInt(),
            location = stateManager.getCurrentLocation() ?: "unknown",
            temReuniao = MeetingManager.emReuniao,
            context = context
        )

        val jaSalvo = GlobalPrefs.getPreference(estado, "Ajustar_Brilho")
        if (jaSalvo != novoBrilho) {
            GlobalPrefs.savePreference(estado, "Ajustar_Brilho", novoBrilho)
        } else {
            Log.d("ActionExecutor", "💾 Preferência já salva com mesmo valor")
        }
    }


    fun onLightUpdated(lightLevel: Float) {
        val now = System.currentTimeMillis()
        if (now - lastLightUpdateTime < 3000) {
            Log.d("ActionExecutor", "⏳ Ignorando leitura de luz recente.")
            return
        }
        lastLightUpdateTime = now

        val timestamp = System.currentTimeMillis()
        val brilhoAtual = getCurrentBrightness()
        val volumeAtual = getCurrentVolume()
        val ringMode = stateManager.getRingMode()
        val luzAtual = lightLevel.toInt()

        val chaveEstado = StateBuilder.buildStateKey(
            brightness = brilhoAtual,
            volume = volumeAtual,
            ringMode = ringMode,
            rawLightLevel = luzAtual,
            location = stateManager.getCurrentLocation() ?: "unknown",
            temReuniao = MeetingManager.emReuniao,
            context = context
        )

        Log.d("ActionExecutor", "🔑 Buscando brilho com chaveEstado: $chaveEstado")
        val preferenciaSalva = GlobalPrefs.getPreference(chaveEstado, "Ajustar_Brilho")

        if (preferenciaSalva != null) {
            Log.d("ActionExecutor", "🧠 Brilho aprendido encontrado: $preferenciaSalva")
            val deltaIdeal = abs(preferenciaSalva - brilhoAtual)

            if (!GlobalPrefs.foiAjustadoManualRecentemente() &&
                !GlobalPrefs.foiAjustadoAutomaticamenteRecentemente()) {
                if (deltaIdeal >= 3) {
                    Log.d("ActionExecutor", "🌟 Aplicando ajuste por Δ dinâmica (Δ = $deltaIdeal)")
                    ajustarBrilho(preferenciaSalva)
                    return // Para não continuar e aplicar reward de forma incorreta
                } else {
                    Log.d("ActionExecutor", "🔕 Diferença de brilho pequena (Δ = $deltaIdeal). Não ajustando.")
                }
            } else {
                Log.d("ActionExecutor", "⛔ Ajuste recente detectado. Ignorando brilho aprendido.")
            }
        } else {
            Log.d("ActionExecutor", "⚠️ Nenhum brilho aprendido encontrado para esta chave.")
        }

        val reward = RewardSystem().getReward(
            brightness = brilhoAtual,
            volume = volumeAtual,
            ringMode = ringMode,
            lightLevel = lightLevel,
            previousBrightness = brilhoAtual,
            previousVolume = volumeAtual
        )

        logHelper.salvarLog(
            timestamp = timestamp,
            localizacao = chaveEstado,
            luz = lightLevel,
            brilho = brilhoAtual,
            volume = volumeAtual,
            acao = "Atualização de Luz Ambiente",
            recompensa = reward,
            proximoEstado = chaveEstado,
            volumeSalvo = "N/A",
            brilhoSalvo = preferenciaSalva?.toString() ?: "N/A"
        )
    }

    fun executeAction(stateKey: String) {
        val currentState = StateBuilder.buildStateKey(
            brightness = getCurrentBrightness(),
            volume = getCurrentVolume(),
            ringMode = stateManager.getRingMode(),
            rawLightLevel = stateManager.getLightLevel().toInt(),
            location = stateManager.getCurrentLocation() ?: "unknown",
            temReuniao = MeetingManager.emReuniao,
            context = context
        )

        val isCurrentState = (stateKey == currentState)
        Log.d("ActionExecutor", "🔍 StateKey é atual? $isCurrentState")

        val possibleActions = mutableListOf("AumentarBrilho", "DiminuirBrilho", "AumentarVolume", "DiminuirVolume").apply {
            if (MeetingManager.emReuniao) removeAll(listOf("AumentarVolume", "DiminuirVolume"))
        }

        val targetState = if (isCurrentState) stateKey else currentState
        val action = qLearningAgent.selectActionSoftmax(targetState, possibleActions)
        Log.d("ActionExecutor", "🔧 Aplicando ação: $action")

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val currentBrightness = getCurrentBrightness()
        val currentVolume = getCurrentVolume()

        val lightCluster = stateManager.getLightLevel().toFloat().getLightCluster()
        val prefBrilho = GlobalPrefs.getBrightnessForLightCluster(lightCluster)

        if (prefBrilho != null && prefBrilho != currentBrightness &&
            !GlobalPrefs.foiAjustadoAutomaticamenteRecentemente()) {
            ajustarBrilho(prefBrilho)
            return
        }

        when (action) {
            "AumentarBrilho" -> {
                if (currentBrightness >= 255) return
                val novoBrilho = (currentBrightness + 10).coerceAtMost(255)
                if (abs(novoBrilho - currentBrightness) >= 5) ajustarBrilho(novoBrilho)
            }
            "DiminuirBrilho" -> {
                if (currentBrightness <= 20) return
                val novoBrilho = (currentBrightness - 10).coerceAtLeast(0)
                if (abs(novoBrilho - currentBrightness) >= 5) ajustarBrilho(novoBrilho)
            }
            "AumentarVolume" -> {
                val novoVolume = (currentVolume + 1).coerceAtMost(maxVolume)
                if (novoVolume != currentVolume && !GlobalPrefs.foiAjustadoAutomaticamenteRecentemente()) {
                    setVolume(novoVolume)
                }
            }
            "DiminuirVolume" -> {
                val novoVolume = (currentVolume - 1).coerceAtLeast(0)
                if (novoVolume != currentVolume && !GlobalPrefs.foiAjustadoAutomaticamenteRecentemente()) {
                    setVolume(novoVolume)
                }
            }
            else -> Log.d("ActionExecutor", "⏭ Nenhuma ação executada")
        }

        val nextState = StateBuilder.buildStateKey(
            brightness = getCurrentBrightness(),
            volume = getCurrentVolume(),
            ringMode = stateManager.getRingMode(),
            rawLightLevel = stateManager.getLightLevel().toInt(),
            location = stateManager.getCurrentLocation() ?: "unknown",
            temReuniao = MeetingManager.emReuniao,
            context = context
        )

        val reward = RewardSystem().getReward(
            brightness = getCurrentBrightness(),
            volume = getCurrentVolume(),
            ringMode = stateManager.getRingMode(),
            lightLevel = stateManager.getLightLevel().toFloat(),
            previousBrightness = currentBrightness,
            previousVolume = currentVolume
        )

        qLearningAgent.updateQTable(
            if (isCurrentState) stateKey else currentState,
            action,
            nextState,
            reward
        )

        Log.d("ActionExecutor", "🏁 Ação concluída: $action | Recompensa: $reward")
    }

    @Deprecated("Use executeAction(stateKey: String) com StateBuilder.buildStateKey()")
    fun executeAction(action: String, value: Int) {
        executeAction(StateBuilder.buildStateKey(
            brightness = getCurrentBrightness(),
            volume = getCurrentVolume(),
            ringMode = stateManager.getRingMode(),
            rawLightLevel = stateManager.getLightLevel().toInt(),
            location = stateManager.getCurrentLocation() ?: "unknown",
            temReuniao = MeetingManager.emReuniao,
            context = context
        ))
    }

    fun setVolume(value: Int) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (audioManager.ringerMode == AudioManager.RINGER_MODE_SILENT) {
            Log.d("ActionExecutor", "🔕 Modo silencioso ativo - bloqueando ajuste de volume.")
            return
        }
        val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val newVolume = value.coerceIn(0, maxVolume)
        if (getCurrentVolume() != newVolume) {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newVolume, AudioManager.FLAG_SHOW_UI)
            GlobalPrefs.marcarMudancaAutomatica()
            Log.d("ActionExecutor", "🔊 Volume ajustado para $newVolume")
        }
    }

    fun setRingMode(mode: String) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val novoModo = when (mode) {
            "Normal" -> AudioManager.RINGER_MODE_NORMAL
            "Vibração" -> AudioManager.RINGER_MODE_VIBRATE
            "Silencioso" -> AudioManager.RINGER_MODE_SILENT
            else -> return
        }

        if (audioManager.ringerMode != novoModo && !GlobalPrefs.foiAjustadoAutomaticamenteRecentemente()) {
            audioManager.ringerMode = novoModo
            GlobalPrefs.marcarMudancaAutomatica()
            Log.d("ActionExecutor", "🔔 Modo de toque ajustado para $mode")
        }
    }

   /* fun getCurrentBrightness(): Int {
        return try {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        } catch (e: Settings.SettingNotFoundException) {
            128
        }
    }*/
//18:59 dia 01
    fun getCurrentBrightness(): Int {
        // Remove a implementação duplicada e usa apenas BrightnessUtils
        return BrightnessUtils.getCurrentBrightness(context)
    }

    fun getCurrentVolume(): Int {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
    }
}