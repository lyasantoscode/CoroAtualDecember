package com.application.myapplication.qlearning

import HeadphoneReceiver
import LogHelper
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.Log
import kotlin.math.abs

class LearningService : Service() {

    private lateinit var lightSensorManager: LightSensorManager
    private lateinit var stateManager: StateManager
    private lateinit var qLearningAgent: QLearningAgent
    private lateinit var actionExecutor: ActionExecutor
    private lateinit var meetingManager: MeetingManager

    private lateinit var handlerThread: HandlerThread
    private lateinit var handler: Handler
    private val interval: Long = 5000
    private lateinit var headphoneReceiver: HeadphoneReceiver


    private var previousBrightness: Int
        get() = ActionExecutor.previousBrightnessGlobal
        set(value) {
            Log.d("LearningService", "📌 Atualizando previousBrightnessGlobal para $value")
            ActionExecutor.previousBrightnessGlobal = value
        }

    private var previousVolume = 0

    override fun onCreate() {
        super.onCreate()

        UserPreferences.init(this)
        ContextHelper.init(this)
        val logHelper = LogHelper(this)

        stateManager = StateManager(this)
        actionExecutor = ActionExecutor(this, logHelper, stateManager)
        qLearningAgent = QLearningAgent.getInstance(this, stateManager)

        //   meetingManager = MeetingManager(this, actionExecutor)
        meetingManager = MeetingManager(this, actionExecutor, qLearningAgent)  //adicionado 22:05 dia 26


        lightSensorManager = LightSensorManager(this, actionExecutor)
        lightSensorManager.register()



        handlerThread = HandlerThread("LearningServiceThread")
        handlerThread.start()
        handler = Handler(handlerThread.looper)
        handler.postDelayed(updateTask, interval)

        val notification = NotificationHelper.createPersistentNotification(this)
        startForeground(2, notification)

        Log.d("LearningService", "🟢 Serviço de aprendizado iniciado")
    }

    private val updateTask = object : Runnable {
        override fun run() {
            val brightness = stateManager.getBrightness()
            val volume = stateManager.getVolume()
            val ringMode = stateManager.getRingMode()
            val lightLevel = stateManager.getLightLevel()
            val location = stateManager.getCurrentLocation() ?: "unknown"
            val isInMeeting = MeetingManager.emReuniao

            val currentState = StateBuilder.buildStateKey(
                brightness = brightness,
                volume = volume,
                ringMode = ringMode,
                rawLightLevel = lightLevel,
                location = location,
                temReuniao = isInMeeting,
                context = this@LearningService
            )

            val batteryEconomyManager = BatteryEconomyManager(this@LearningService)
            if (batteryEconomyManager.shouldSuggestEconomy(isInMeeting)) {
                batteryEconomyManager.suggestActivateEconomy()
            }

            // Detecta mudanças manuais
            if (stateManager.detectBrightnessChange(previousBrightness)) {
                Log.d("LearningService", "💾 Brilho alterado manualmente - salvando.")

                val currentLight = stateManager.getLightLevel()
                UserPreferences.clearConflictingBrightnessPreferences(brightness, currentLight)
                Log.d("LearningService", "🔍 Luz Atual: $currentLight lux | Brilho Salvo: $brightness")
                Log.d("DEBUG_PREFERENCIA", "🔐 Salvando com chave: ${currentState}-Ajustar_Brilho | valor: $brightness")

                UserPreferences.savePreference(currentState, "Ajustar_Brilho", brightness)
                UserPreferences.marcarMudancaManual()

                val lightCluster = (currentLight.toFloat() / 50).toInt() * 50
                UserPreferences.saveBrightnessForCluster("CLUSTER_$lightCluster", brightness)
            }

            if (stateManager.detectVolumeChange(previousVolume)) {
                Log.d("LearningService", "💾 Volume alterado manualmente - salvando.")
                UserPreferences.savePreference(currentState, "Ajustar_Volume", volume)
                UserPreferences.marcarMudancaManual()
            }

            previousBrightness = brightness
            previousVolume = volume

            if (UserPreferences.foiAjustadoManualRecentemente()) {
                val ultimaAutomatica = UserPreferences.ultimaMudancaAutomatica
                val ultimaManual = UserPreferences.ultimaMudancaManual
                val tempoEntre = ultimaManual - ultimaAutomatica

                val reward = if (tempoEntre in 1..15_000) {
                    Log.d("LearningService", "❌ Penalização: ajuste manual logo após automático.")
                    -10.0f
                } else {
                    RewardSystem().getReward(
                        brightness, volume, ringMode, lightLevel.toFloat(),
                        previousBrightness, previousVolume
                    )
                }

                qLearningAgent.updateQTable(currentState, "AjusteManual", currentState, reward)
                qLearningAgent.saveQTable()
                Log.d("LearningService", "📚 Aprendizado com correção manual. Recompensa: $reward")

                UserPreferences.registrarCorrecaoManual(currentState)
                if (UserPreferences.getCorrecaoManualCount(currentState) >= 3) {
                    Log.d("LearningService", "✅ Correção manual consistente detectada. Atualizando preferência salva.")
                    UserPreferences.savePreference(currentState, "Ajustar_Brilho", brightness)
                    val cluster = lightLevel.toFloat().getLightCluster()
                    UserPreferences.saveBrightnessForCluster(cluster, brightness)
                    UserPreferences.resetarCorrecaoManual(currentState)
                }

                handler.postDelayed(this, interval)
                return
            }

            // 1️⃣ Primeiro tenta aplicar preferência aprendida diretamente pelo estado completo
            Log.d("DEBUG_PREFERENCIA", "🔍 Buscando preferência com chave: ${currentState}-Ajustar_Brilho")

            val preferredFromState = UserPreferences.getPreferredBrightness(currentState)
            if (preferredFromState != null) {
                val delta = abs(preferredFromState - brightness)
                if (delta >= 10) {
                    Log.d("LearningService", "📌 Aplicando preferência manual aprendida por estado: $preferredFromState")
                    actionExecutor.ajustarBrilho(preferredFromState)
                    previousBrightness = preferredFromState
                    handler.postDelayed(this, interval)
                    return
                }
            }


            // 2️⃣ Se não houver valor aprendido específico, tenta comportamento dominante
            val brilhoDominante = BehaviorGeneralizer.getDominantBrightness(this@LearningService, currentState)
            if (brilhoDominante != null && abs(brilhoDominante - brightness) >= 5) {
                Log.d("LearningService", "🌟 Usando comportamento dominante generalizado: $brilhoDominante")
                qLearningAgent.reforcarSeNecessario(currentState, "Ajustar_Brilho", currentState, 10.0f)
                qLearningAgent.saveQTable()

                actionExecutor.ajustarBrilho(brilhoDominante)
                previousBrightness = brilhoDominante
                handler.postDelayed(this, interval)
                return
            }

            val preferredBrightness = UserPreferences.getBrightnessForLightLevel(lightLevel)
            if (preferredBrightness != null) {
                val delta = abs(preferredBrightness - brightness)

                if (delta in 45..49 && !UserPreferences.foiAjustadoManualRecentemente()) {
                    Log.d("LearningService", "📉 Δ = $delta está no limite inferior, ignorando ajuste.")
                    handler.postDelayed(this, interval)
                    return
                }

                if (delta >= 10) {
                    Log.d("LearningService", "📌 Aplicando preferência de brilho salva: $preferredBrightness")
                    actionExecutor.ajustarBrilho(preferredBrightness)
                    previousBrightness = preferredBrightness
                    handler.postDelayed(this, interval)
                    return
                } else if (UserPreferences.shouldApplyAutomaticAdjustment(this@LearningService, brightness, preferredBrightness)) {
                    Log.d("LearningService", "📌 Aplicando ajuste automático para brilho $preferredBrightness")
                    actionExecutor.ajustarBrilho(preferredBrightness)
                    previousBrightness = preferredBrightness
                    UserPreferences.marcarMudancaAutomatica()
                    handler.postDelayed(this, interval)
                    return
                }
            }


            val possibleActions = listOf("AumentarBrilho", "DiminuirBrilho", "AumentarVolume", "DiminuirVolume")
            val action = qLearningAgent.chooseAction(currentState, possibleActions)

            val actionValue = when (action) {
                "AumentarBrilho", "DiminuirBrilho" -> 20
                "AumentarVolume", "DiminuirVolume" -> 1
                else -> 10
            }

            if (ringMode == "Silencioso" && (action == "AumentarVolume" || action == "DiminuirVolume")) {
                Log.d("LearningService", "🔕 Silencioso - ignorando volume ($action)")
                handler.postDelayed(this, interval)
                return
            }

            Log.d("LearningService", "🎯 Executando: $action → Valor: $actionValue")
            actionExecutor.executeAction(action, actionValue)
            Log.d("LearningService", "✅ Ação executada com sucesso: $action")

            val newBrightness = stateManager.getBrightness()
            val newVolume = stateManager.getVolume()
            val newRingMode = stateManager.getRingMode()
            val newLightLevel = stateManager.getLightLevel()
            val newLocation = stateManager.getCurrentLocation() ?: "unknown"

            val newState = StateBuilder.buildStateKey(
                brightness = newBrightness,
                volume = newVolume,
                ringMode = newRingMode,
                rawLightLevel = newLightLevel,
                location = newLocation,
                temReuniao = MeetingManager.emReuniao,
                context = this@LearningService
            )

            val currentBrightnessAfterAction = newBrightness
            
        //    val currentBrightnessAfterAction = stateManager.getBrightness()
            val preferredBrightnessForReward = UserPreferences.getBrightnessForLightLevel(lightLevel) ?: -1

            val reward = if (preferredBrightnessForReward != -1 && abs(currentBrightnessAfterAction - preferredBrightnessForReward) > 30) {
                Log.d("LearningService", "⚠️ PENALIDADE EXTREMA aplicada (desvio >30 do preferido)")
                -10f
            } else {
                RewardSystem().getReward(
                    brightness = currentBrightnessAfterAction,
                    volume = stateManager.getVolume(),
                    ringMode = stateManager.getRingMode(),
                    lightLevel = lightLevel.toFloat(),
                    previousBrightness = previousBrightness,
                    previousVolume = previousVolume,
                    isWatchingMedia = ContextHelper.isVideoPlaying(),
                    isSleeping = ContextHelper.isUserSleeping(),
                    isInQuietPlace = ContextHelper.isInQuietLocation(),
                    batteryLevel = ContextHelper.getBatteryLevel()
                ).coerceAtLeast(-5f)
            }

            qLearningAgent.updateQTable(currentState, action, newState, reward)
            qLearningAgent.saveQTable()
            qLearningAgent.logQTableContents()
            Log.d("LearningService", "📈 Aprendizado: $currentState ➡ $newState | Ação: $action | Recompensa: $reward")

            handler.postDelayed(this, interval)
        }
    }


    private fun registerHeadphoneReceiver() {
        headphoneReceiver = HeadphoneReceiver(meetingManager)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_HEADSET_PLUG)
            addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED)
        }
        registerReceiver(headphoneReceiver, filter)
    }

    override fun onDestroy() {
        handler.removeCallbacks(updateTask)
        handlerThread.quitSafely()
        lightSensorManager.unregister()

        try {
            unregisterReceiver(headphoneReceiver)
        } catch (e: IllegalArgumentException) {
            Log.w("LearningService", "Tentativa de desregistrar receiver que não estava registrado")
        }


        Log.d("LearningService", "🛑 Serviço de aprendizado finalizado")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}