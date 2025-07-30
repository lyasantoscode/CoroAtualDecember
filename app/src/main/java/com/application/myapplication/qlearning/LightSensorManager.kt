package com.application.myapplication.qlearning

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.Log
import kotlin.math.abs

class LightSensorManager(
    private val context: Context,
    private val actionExecutor: ActionExecutor
) : SensorEventListener {

    private val sensorManager by lazy {
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    }
    private val lightSensor by lazy {
        sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)
    }

    var currentLightLevel: Float = 0f
        private set

    private var isRegistered = false
    private var primeiraLeituraFeita = false
    private var onFirstValidReading: (() -> Unit)? = null
    private var ultimaLeituraRegistrada = -1f
    private var lastSignificantChangeTime = 0L

    // Configurações dinâmicas
    private val minUpdateInterval = 1000L // 1 segundo entre atualizações
    private val baseDeadband = 1f

    fun setOnFirstValidReadingListener(callback: () -> Unit) {
        onFirstValidReading = callback
    }

    fun register() {
        if (!isRegistered && lightSensor != null) {
            sensorManager.registerListener(
                this,
                lightSensor,
                SensorManager.SENSOR_DELAY_NORMAL
            )
            isRegistered = true
            Log.d("LightSensor", "✅ Sensor registrado (max range: ${lightSensor!!.maximumRange} lux)")
        } else if (lightSensor == null) {
            currentLightLevel = 50f
            Log.w("LightSensor", "⚠️ Sensor de luz não disponível! Usando valor padrão 50 lux")
        }
    }

    fun unregister() {
        if (isRegistered) {
            sensorManager.unregisterListener(this)
            isRegistered = false
            Log.d("LightSensor", "✅ Sensor desregistrado")
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val now = System.currentTimeMillis()
        event?.values?.firstOrNull()?.let { novaLeitura ->
            val deadband = calculateDynamicDeadband(novaLeitura)

            if (shouldIgnoreReading(novaLeitura, now, deadband)) {
                return
            }

            updateLightLevel(novaLeitura, now)
        }
    }

    /*private fun calculateDynamicDeadband(currentLux: Float): Float {
        return when {
            currentLux < 10 -> 0.5f // Alta precisão em ambientes muito escuros
            currentLux < 50 -> 1f
            currentLux < 1000 -> 2f
            else -> 5f // Tolerância maior em ambientes muito iluminados
        }
    }*/
//apenas testando mais teste
    private fun calculateDynamicDeadband(currentLux: Float): Float {
        return when {
            currentLux < 10 -> 0.3f  // Mais sensível
            currentLux < 50 -> 0.5f   // Reduzido de 1f para 0.5f
            currentLux < 1000 -> 2f
            else -> 5f
        }
    }

    private fun shouldIgnoreReading(
        newReading: Float,
        currentTime: Long,
        deadband: Float
    ): Boolean {
        return (abs(newReading - ultimaLeituraRegistrada) < deadband &&
                (currentTime - lastSignificantChangeTime < minUpdateInterval))
    }

    private fun updateLightLevel(newReading: Float, timestamp: Long) {
        ultimaLeituraRegistrada = newReading
        currentLightLevel = newReading
        lastSignificantChangeTime = timestamp

        actionExecutor.onLightUpdated(newReading)
        Log.d("LightSensor", "🌞 Lux: ${"%.1f".format(newReading)} (Δ${"%.1f".format(newReading - currentLightLevel)})")

        if (!primeiraLeituraFeita && newReading > 0f) {
            primeiraLeituraFeita = true
            onFirstValidReading?.invoke()
            Log.d("LightSensor", "🎉 Primeira leitura válida: ${newReading}lux")
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        Log.d("LightSensor", "🔧 Precisão alterada: ${when(accuracy) {
            SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> "Alta"
            SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> "Média"
            SensorManager.SENSOR_STATUS_ACCURACY_LOW -> "Baixa"
            else -> "Desconhecida ($accuracy)"
        }}")
    }
}