package com.application.myapplication.qlearning

import android.util.Log
import java.util.Calendar
import kotlin.math.abs

class RewardSystem {

    private val isDebug = true  //
    private val rewardHistory = ArrayDeque<Float>(10)

    fun getReward(
        brightness: Int,
        volume: Int,
        ringMode: String,
        lightLevel: Float,
        previousBrightness: Int,
        previousVolume: Int,
        isWatchingMedia: Boolean = false,
        isSleeping: Boolean = false,
        isInQuietPlace: Boolean = false,
        batteryLevel: Int = 100
    ): Float {
        if (UserPreferences.isManualAdjustmentProtected()) {
            log("🛡️ Período de graça ativo - zerando penalidades")
            return 0f
        }



        val idealBrightness = estimateIdealBrightness(lightLevel)
        val diffBrightness = abs(brightness - idealBrightness)
        val deltaBrightness = abs(brightness - previousBrightness)
        val deltaVolume = abs(volume - previousVolume)
        val isNightTime = isNightHour()

        var reward = 0f
        reward += evaluateBrightnessGranular(brightness, idealBrightness)
        reward += evaluateConsistency(brightness, previousBrightness)
        reward += evaluateVolume(volume, ringMode, isNightTime)
        reward += evaluateRingMode(ringMode, isNightTime)
        reward += evaluateChanges(deltaBrightness, deltaVolume)
        reward += evaluateDistanceFromIdeal(diffBrightness)
        reward += evaluateContext(
            brightness, volume, ringMode,
            isWatchingMedia, isSleeping, isInQuietPlace, batteryLevel
        )

        if (reward >= 18f) {
            val avg = averageRecentReward()
            if (avg >= 15f) {
                reward += 5f
                log("🔥 Consistência alta → bônus extra! Média = $avg")
            }
        }

        val alignmentBonus = listOf(
            reward > 15f,
            !isSleeping,
            !isInQuietPlace,
            batteryLevel >= 30
        ).count { it }
        if (alignmentBonus >= 3) {
            reward += 2f
            log("🎉 Alinhamento ideal de condições → bônus extra!")
        }
//adicionado hoje dia 1,as 13:17
        if (lightLevel > 50f && brightness < idealBrightness - 15) {
            reward -= 10f  // Penalidade pesada
            log("⛔ [SANITY CHECK] Luz alta ($lightLevel lux) + brilho baixo ($brightness%) → penalizado!")
        }


        reward = reward.coerceIn(-8f, 25f)

        updateRewardHistory(reward)

        logSummary(reward, lightLevel, idealBrightness, brightness, diffBrightness, volume, ringMode)

        return reward
    }

    private fun isNightHour(): Boolean {
        val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return currentHour >= 22 || currentHour <= 6
    }

    /*private fun estimateIdealBrightness(lightLevel: Float): Int {
        return (lightLevel * 0.6f).toInt().coerceIn(30, 255)
    }*/

    //ajustado dia 30 as 22:53 ate estivamativeideal //ajustando de novo as 13:12 dia 01
    private fun evaluateBrightnessGranular(brightness: Int, ideal: Int): Float {
        val diff = abs(brightness - ideal)
        return when {
            // Luz alta (ideal >= 70) → Penalizar diminuição excessiva
            ideal >= 70 && brightness < ideal - 20 -> {
                log("⚠️ [LUZ ALTA] Brilho muito baixo para ambiente claro → penalidade")
                -8f
            }
            // Luz média/baixa → Lógica original ajustada
            diff < 5 -> 15f
            diff < 15 -> 10f
            diff < 30 -> if (brightness < ideal) 5f else -3f
            diff < 50 -> -5f
            else -> -7f
        }.also { reward ->
            log("📊 Brilho: $brightness% | Ideal: $ideal% | Recompensa: $reward")
        }
    }

    private fun estimateIdealBrightness(lightLevel: Float): Int {
        return when {
            lightLevel < 10f -> 20
            lightLevel < 30f -> 30
            lightLevel < 50f -> 50
            lightLevel < 80f -> 70
            lightLevel < 120f -> 90
            else -> 100  // Limite máximo para evitar brilho excessivo
        }.also { ideal ->
            log("💡 Nível de luz: ${"%.1f".format(lightLevel)} lux → Brilho ideal: $ideal%")
        }
    }

    private fun evaluateConsistency(brightness: Int, lastBrightness: Int): Float {
        val delta = abs(brightness - lastBrightness)
        return if (delta < 10) {
            log("🔄 Consistência de brilho mantida (Δ<$delta)")
            5f
        } else {
            0f
        }
    }

    private fun evaluateVolume(volume: Int, ringMode: String, isNightTime: Boolean): Float {
        var reward = when {
            volume in 2..6 -> {
                log("🔊 Volume em faixa ideal")
                5f
            }
            volume == 0 && ringMode != "Silencioso" -> {
                log("⚠️ Volume 0 sem modo silencioso")
                -2f
            }
            volume >= 7 -> {
                log("⚠️ Volume muito alto")
                -2f
            }
            else -> {
                log("🔊 Volume aceitável")
                0f
            }
        }

        if (isNightTime && volume > 3) {
            reward -= 2f
            log("🌙 [NOITE] Penalidade por volume alto")
        }
        return reward
    }

    private fun evaluateRingMode(ringMode: String, isNightTime: Boolean): Float {
        return when {
            ringMode == "Silencioso" && isNightTime -> {
                log("🌙 [NOITE] Modo silencioso adequado")
                5f
            }
            ringMode == "Silencioso" && !isNightTime -> {
                log("⚠️ Modo silencioso de dia")
                -2f
            }
            else -> {
                0f
            }
        } + if (isNightTime && ringMode != "Silencioso") {
            log("🌙 [NOITE] Penalidade por não estar no modo silencioso")
            -2f
        } else 0f
    }

    private fun evaluateChanges(deltaBrightness: Int, deltaVolume: Int): Float {
        var penalty = 0f
        if (deltaBrightness > 80) {
            penalty -= 3f
            log("⚠️ Mudança muito brusca de brilho (Δ$deltaBrightness)")
        } else if (deltaBrightness in 40..80) {
            penalty -= 1.5f
            log("⚠️ Mudança moderada de brilho (Δ$deltaBrightness)")
        }

        if (deltaVolume > 3) {
            penalty -= 1.5f
            log("⚠️ Mudança brusca de volume (Δ$deltaVolume)")
        }
        return penalty
    }

    private fun evaluateDistanceFromIdeal(diff: Int): Float {
        return when {
            diff < 10 -> {
                log("🎯 Muito próximo do ideal (Δ$diff)")
                5f
            }
            diff < 25 -> {
                log("📏 Dentro da faixa aceitável (Δ$diff)")
                2f
            }
            diff < 50 -> {
                log("📏 Fora da faixa ideal (Δ$diff)")
                0f
            }
            else -> {
                log("⚠️ Muito longe do ideal (Δ$diff)")
                -2f
            }
        }
    }

    private fun evaluateContext(
        brightness: Int,
        volume: Int,
        ringMode: String,
        isWatchingMedia: Boolean,
        isSleeping: Boolean,
        isInQuietPlace: Boolean,
        batteryLevel: Int
    ): Float {
        var reward = 0f

        if (batteryLevel < 20 && brightness > 150) {
            reward -= 3f
            log("🔋 Bateria fraca + brilho alto → penalização")
        }

        if (isWatchingMedia && volume >= 5) {
            reward += 2f
            log("🎬 Assistindo mídia → recompensa por volume adequado")
        }

        if (isSleeping) {
            if (volume > 1) {
                reward -= 2f
                log("💤 Volume alto durante sono → penalidade")
            }
            if (brightness > 50) {
                reward -= 1.5f
                log("💤 Brilho alto durante sono → penalidade")
            }
            if (ringMode != "Silencioso") {
                reward -= 2f
                log("💤 Sem modo silencioso durante sono → penalidade")
            }
        }

        if (isInQuietPlace && volume > 3) {
            reward -= 2f
            log("📚 Local silencioso → volume alto penalizado")
        }

        return reward
    }

    private fun updateRewardHistory(reward: Float) {
        if (rewardHistory.size >= 10) rewardHistory.removeFirst()
        rewardHistory.addLast(reward)
    }

    private fun averageRecentReward(): Float {
        return if (rewardHistory.isEmpty()) 0f else rewardHistory.sum() / rewardHistory.size
    }

    private fun logSummary(
        reward: Float,
        lightLevel: Float,
        ideal: Int,
        brightness: Int,
        diff: Int,
        volume: Int,
        ringMode: String
    ) {
        val label = when {
            reward >= 15f -> "🏆 Excelente ajuste"
            reward in 8f..14f -> "👍 Ajuste bom"
            reward in 1f..7f -> "👌 Ajuste aceitável"
            reward <= 0f -> "⚠️ Provável desconforto"
            else -> "🤔 Neutro"
        }

        log("🌞 Luz=$lightLevel | Ideal=$ideal | Brilho=$brightness | Δ=$diff")
        log("🔊 Volume=$volume | Modo=$ringMode | Reward final=$reward")
        log("📌 Avaliação: $label")
    }

    private fun log(message: String) {
        if (isDebug) {
            Log.d("RewardSystem", message)
        }
    }


}
