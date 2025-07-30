package com.application.myapplication.qlearning

import LogHelper
import android.app.Notification
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.IBinder
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Log
import android.database.ContentObserver
import android.provider.Settings
import android.media.AudioManager

class ContextService : Service() {

    private lateinit var lightSensorManager: LightSensorManager
    private lateinit var handlerThread: HandlerThread
    private lateinit var handler: Handler
    private lateinit var meetingManager: MeetingManager
    private lateinit var actionExecutor: ActionExecutor
    private lateinit var stateManager: StateManager
    private lateinit var logHelper: LogHelper
    private lateinit var volumeReceiver: BroadcastReceiver
    private lateinit var brightnessObserver: ContentObserver // 👈 Adicionado aqui!
    private lateinit var qLearningAgent: QLearningAgent

    private val intervalo = 5 * 60 * 1000L // 5 minutos

    override fun onCreate() {
        super.onCreate()
        Log.d("ContextService", "🟢 Serviço de contexto iniciado")

        // Inicializações
        UserPreferences.init(this)
        logHelper = LogHelper(this)
        stateManager = StateManager(this)
        actionExecutor = ActionExecutor(this, logHelper, stateManager)
        qLearningAgent = QLearningAgent.getInstance(this, stateManager)
        meetingManager = MeetingManager(this, actionExecutor, qLearningAgent)
        lightSensorManager = LightSensorManager(this, actionExecutor)
        lightSensorManager.register()

        // 🚀 Inicia o serviço de aprendizado
        val learningIntent = Intent(this, LearningService::class.java)
        startService(learningIntent)
        Log.d("ContextService", "🚀 LearningService iniciado automaticamente!")

        // 🎧 Observador de volume manual
        volumeReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == "android.media.VOLUME_CHANGED_ACTION") {
                    val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                    val volume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)

                    if (!UserPreferences.foiAjustadoAutomaticamenteRecentemente()) {
                        Log.d("VolumeReceiver", "📲 Ajuste manual de volume detectado: $volume")
                        UserPreferences.marcarMudancaManual()
                    }
                }
            }
        }

        val filtro = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        registerReceiver(volumeReceiver, filtro)

        // 🕶️ Observador de brilho manual
        brightnessObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {

            override fun onChange(selfChange: Boolean) {

                val atual = try {
                    Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS)
                } catch (e: Exception) {
                    Log.e("BrightnessObserver", "Erro ao ler brilho: ${e.message}")
                    return
                }

             /*   if (!UserPreferences.foiAjustadoAutomaticamenteRecentemente()) {
                    Log.d("BrightnessObserver", "📲 Ajuste manual de brilho detectado: $atual")
                    UserPreferences.marcarMudancaManual()
                }*/
                if (!UserPreferences.foiAjustadoAutomaticamenteRecentemente()) {
                    Log.d("BrightnessObserver", "📲 Ajuste manual de brilho detectado: $atual")

                    UserPreferences.marcarMudancaManual()

                    val luz = StateHolder.stateManager?.getLightLevel() ?: 0
                    val volume = StateHolder.stateManager?.getVolume() ?: 0
                    val ringMode = StateHolder.stateManager?.getRingMode() ?: "Normal"
                    val location = StateHolder.stateManager?.getCurrentLocationId()?.toString() ?: "Desconhecido"
                    val temReuniao = UserPreferences.getBooleanPreference("temReuniao")


                    val stateKey = StateBuilder.buildStateKey(
                        brightness = atual,
                        volume = volume,
                        ringMode = ringMode,
                        rawLightLevel = luz,
                        location = location,
                        temReuniao = temReuniao,
                        context = applicationContext
                    )

                    Log.d("BrightnessObserver", "💾 Salvando manualmente stateKey: $stateKey com valor: $atual")

                    // Salva manualmente
                    UserPreferences.savePreference(stateKey, "Ajustar_Brilho", atual)

                    // Reforça aprendizagem
                    qLearningAgent.reinforceManualAdjustment(stateKey, atual)

                    Log.d("BrightnessObserver", "💾 Preferência manual registrada: $atual para $stateKey")
                }

            }
        }

        contentResolver.registerContentObserver(
            Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS),
            false,
            brightnessObserver
        )

        // 🔔 Notificação persistente
        val notification: Notification = NotificationHelper.createPersistentNotification(this)
        startForeground(1, notification)

        // ⏳ Verificação cíclica
        handlerThread = HandlerThread("ContextServiceThread")
        handlerThread.start()
        handler = Handler(handlerThread.looper)
        handler.post(verificacaoCiclica)
    }

    private val verificacaoCiclica = object : Runnable {
        override fun run() {
            Log.d("ContextService", "🔄 Verificação cíclica iniciada...")
            meetingManager.verificarReuniaoAtual()
            handler.postDelayed(this, intervalo)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(verificacaoCiclica)
        handlerThread.quitSafely()
        lightSensorManager.unregister()
        unregisterReceiver(volumeReceiver)
        contentResolver.unregisterContentObserver(brightnessObserver) // 👈 Agora liberando o ContentObserver!
        Log.d("ContextService", "🛑 Serviço de contexto finalizado")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
