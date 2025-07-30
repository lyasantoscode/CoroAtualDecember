package com.application.myapplication.qlearning

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.application.myapplication.util.BrightnessUtils
import com.google.gson.Gson
import java.io.File
import kotlin.math.exp
import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random
import com.google.gson.reflect.TypeToken
import kotlin.math.pow

class QLearningAgent private constructor(
    private val context: Context,
    private val alpha: Float = 0.2f,
    private val gamma: Float = 0.95f,
    private var epsilon: Float = 0.2f
) {
    private lateinit var stateManager: StateManager

    companion object {
        @Volatile
        private var instance: QLearningAgent? = null

        fun getInstance(
            context: Context,
            externalStateManager: StateManager,
            alpha: Float = 0.5f,
            gamma: Float = 0.9f,
            epsilon: Float = 0.2f
        ): QLearningAgent {
            return instance ?: synchronized(this) {
                instance ?: QLearningAgent(
                    context.applicationContext,
                    alpha,
                    gamma,
                    epsilon
                ).also { newInstance ->
                    newInstance.stateManager = externalStateManager
                    instance = newInstance
                }
            }
        }
    }

    // Adicione estas novas propriedades: adicionado bloco abaixo as 16:17
    private var explorationRate: Double = 0.68 // Valor inicial alto
    private val explorationMin: Double = 0.1  // Valor mínimo
    private val explorationDecay: Double = 0.995 // Fator de decaimento
    var iterationCount: Int = 0
    //--adicionado bloco acima as 16:17-----------------------------

    private val lock = Any()  // 🔒 Para sincronizar acesso à qTable
    private val qTableStorage = QTableStorage(context)
    private val actions =
        listOf("AumentarBrilho", "DiminuirBrilho", "AumentarVolume", "DiminuirVolume")
    private val reforcosRecentes = mutableSetOf<String>()
    private val interactionCounts = mutableMapOf<String, Int>()
    private val MAX_STATES = 1000
    private val accessCounts = mutableMapOf<String, Int>()


    private val qTable: MutableMap<String, MutableMap<String, Double>> = synchronized(lock) {
        qTableStorage.load().toMutableMap().also { loaded ->
            if (loaded.isEmpty()) {
                loaded["initial_state"] =
                    actions.associateWith { Random.nextDouble(-0.5, 0.5) }.toMutableMap()
            }
        }
    }

    fun chooseAction(state: String, possibleActions: List<String>): String {
        val locationId = stateManager.getCurrentLocationId()?.toString() ?: "Desconhecido"
        val lightLevel = stateManager.getLightLevel().toSafeLightLevel()
        val temReuniao = MeetingManager.emReuniao
        val currentBrightness = stateManager.getBrightness()

        val locationState = StateBuilder.buildStateKey(
            brightness = currentBrightness,
            volume = stateManager.getVolume(),
            ringMode = stateManager.getRingMode(),
            rawLightLevel = lightLevel,
            location = locationId,
            temReuniao = temReuniao,
            context = context
        )


        // 🔥 1. Preferência Persistente
        val brilhoRecomendado = UserPreferences.getRecommendedBrightness(lightLevel)
        if (brilhoRecomendado != null) {
            if (UserPreferences.shouldAdjustBrightness(currentBrightness, brilhoRecomendado)) {
                Log.d("DecisionFlow", "✨ Preferência persistente encontrada: $brilhoRecomendado")
                return if (brilhoRecomendado > currentBrightness) "AumentarBrilho" else "DiminuirBrilho"
            }
        }

        // 🔥 2. Comportamento Dominante (BehaviorGeneralizer)
        BehaviorGeneralizer.getDominantBrightness(context, locationState)?.let { dominantBrightness ->
            val diff = currentBrightness - dominantBrightness
            when {
                diff < -10 -> {
                    Log.d("DecisionFlow", "🌟 [DOMINANTE] Aumentando brilho (dominante: $dominantBrightness)")
                    return "AumentarBrilho"
                }
                diff > 10 -> {
                    Log.d("DecisionFlow", "🌟 [DOMINANTE] Diminuindo brilho (dominante: $dominantBrightness)")
                    return "DiminuirBrilho"
                }
                else -> {
                    Log.d("DecisionFlow", "✅ [DOMINANTE] Brilho já alinhado (Atual: $currentBrightness | Dominante: $dominantBrightness)")
                }
            }
        }


        if (lightLevel in 50..300 && currentBrightness < 50) {
            Log.d("DecisionFlow", "💡🔆 Ambiente claro e brilho muito baixo")
            return "AumentarBrilho"
        }
        if (lightLevel < 30) {
            if (currentBrightness > 70) {
                Log.d("DecisionFlow", "🌑 Ambiente escuro e brilho muito alto")
                return "DiminuirBrilho"
            }
            if (currentBrightness < 30) {
                Log.d("DecisionFlow", "🌑 Ambiente escuro e brilho muito baixo")
                return "AumentarBrilho"
            }
        }

        // 🔥 4. Q-Learning (última instância)
        val action = selectActionSoftmax(locationState, possibleActions)
        Log.d("DecisionFlow", "🎯 Ação escolhida via Q-Learning: $action")
        return action
    }


    fun updateQTable(currentState: String, action: String, nextState: String, reward: Float) {
        synchronized(lock) {
            // Fator de aprendizagem adaptativo
            val learningRate = when {
                isStateWellExplored(currentState) -> 0.1 // Ajustes finos em estados conhecidos
                else -> 0.7 // Aprendizado rápido em novos estados
            }

            val currentQValue =
                qTable.getOrPut(currentState) { mutableMapOf() }.getOrDefault(action, 0.0)
            val maxNextQValue =
                qTable.getOrPut(nextState) { mutableMapOf() }.values.maxOrNull() ?: 0.0

            val newQValue = currentQValue + learningRate * (reward + gamma * maxNextQValue - currentQValue)

            Log.d(
                "QLearning",
                "🧠 Aprendizado: Estado: ${currentState.take(20)}... | " +
                        "Ação: $action | Recompensa: $reward | " +
                        "Novo Q-value: ${"%.2f".format(newQValue)} | " +
                        "Taxa: ${"%.2f".format(learningRate)}"
            )

            qTable[currentState]!![action] = newQValue

            // Atualiza contagem de acessos
            accessCounts[currentState] = accessCounts.getOrDefault(currentState, 0) + 1

            if (qTable.size > MAX_STATES) {
                pruneOldStates()
            }

            qTableStorage.save(qTable)
        }
    }


    fun reforcarSeNecessario(currentState: String, action: String, nextState: String, reward: Float) {
        val chave = "$currentState|$action"
        if (reforcosRecentes.contains(chave)) {
            Log.d("QLearning", "♻️ Reforço ignorado (já aplicado recentemente): $chave")
            return
        }

        updateQTable(currentState, action, nextState, reward)
        reforcosRecentes.add(chave)

        Handler(Looper.getMainLooper()).postDelayed({
            reforcosRecentes.remove(chave)
            Log.d("QLearning", "🧹 Reforço liberado novamente: $chave")
        }, 10_000)
    }


    fun saveQTable() {
        synchronized(lock) {
            qTableStorage.save(qTable)
        }
    }

    fun logQTableContents() {
        synchronized(lock) {
            Log.d("QLearning", "📂 Q-Table completa:")
            qTable.forEach { (state, actions) ->
                Log.d("QLearning", "🧠 Estado: $state")
                actions.forEach { (action, value) ->
                    Log.d("QLearning", "   👉 $action → Q: %.2f".format(value))
                }
            }
        }
    }

    private fun pruneOldStates() {
        val statesToRemove = accessCounts.entries
            .sortedBy { it.value } // Menos usados primeiro
            .take(qTable.size - MAX_STATES)

        for ((state, _) in statesToRemove) {
            qTable.remove(state)
            accessCounts.remove(state)
        }

        Log.d("QLearning", "🚮 Estados antigos removidos: ${statesToRemove.size}")
    }

    // ADICIONADO AS 14:06, E CHAMADO LA EM CIMA EM CHOOSE
    private fun handleManualAdjustment(state: String, brightness: Int): String? {
        // Barreira 3: Verificação de ajuste automático recente
        if (BrightnessUtils.isRecentAutoAdjustment()) {
            Log.d("QLearning", "⏳ Ignorando ajuste manual - ajuste automático recente")
            return null
        }

        val preferredBrightness = UserPreferences.getPreference(state, "Ajustar_Brilho")
        if (preferredBrightness != null && abs(brightness - preferredBrightness) > 5) {
            Log.d("QLearning", "🎯 [AJUSTE MANUAL] Aplicando preferência: $preferredBrightness%")
            return if (brightness < preferredBrightness) "AumentarBrilho" else "DiminuirBrilho"
        }
        return null
    }

    //ADICIONAO AS 14:21 DIA 01, PARA AJUSTES MANUAIS DA PREFERENCIA DO USUARIO
    fun reinforceManualAdjustment(state: String, brightness: Int) {
        // Barreira 3: Verificação final no Q-Learning
        if (BrightnessUtils.isRecentAutoAdjustment()) {
            Log.w("QLearning", "⏸️ Bloqueado: tentativa de reforço após ajuste automático")
            return
        }

        synchronized(lock) {
            // Verificação adicional de origem manual
            if (UserPreferences.foiAjustadoAutomaticamenteRecentemente()) {
                Log.d("QLearning", "🚫 Ignorando reforço - mudança automática recente")
                return
            }

            val preferredBrightness = UserPreferences.getPreference(state, "Ajustar_Brilho") ?: run {
                Log.d("QLearning", "⚠️ Nenhuma preferência manual encontrada para $state")
                return
            }

            val action = if (brightness < preferredBrightness) {
                "AumentarBrilho"
            } else {
                "DiminuirBrilho"
            }

            // Atualiza Q-value com reforço alto (+15)
            val currentQ = qTable.getOrPut(state) { mutableMapOf() }.getOrDefault(action, 0.0)
            val newQ = currentQ + 15.0

            qTable[state]!![action] = newQ
            Log.d("QLearning", "💎 REFORÇO MANUAL: Q[$state][$action] = $newQ (Preferência: $preferredBrightness%)")

            qTableStorage.save(qTable)
        }
    }
//adicionado tudo em 16:24 dia 1
fun selectActionSoftmax(stateKey: String, possibleActions: List<String>): String {
        val stateActions = qTable[stateKey] ?: run {
            Log.d("QLearning", "🆕 Estado novo detectado - usando política aleatória")
            return possibleActions.random()
        }

        // Filtra apenas ações possíveis
        val filteredStateActions = stateActions.filterKeys { it in possibleActions }

        if (filteredStateActions.isEmpty()) {
            Log.d("QLearning", "🔍 Nenhuma ação mapeada - escolhendo aleatoriamente")
            return possibleActions.random()
        }

        // Calcula a "temperatura" baseada na exploração do estado
        val temperature = when {
            isStateWellExplored(stateKey) -> 0.3 // Baixa temperatura para estados conhecidos
            else -> 0.3 + (0.7 * explorationRate) // Mistura entre exploração/explotação
        }

        val softmaxValues = filteredStateActions.mapValues { (_, qValue) ->
            exp(qValue / temperature)
        }

        val total = softmaxValues.values.sum()
        val probabilities = softmaxValues.mapValues { it.value / total }

        Log.d("QLearning", "🌡 Softmax (T=${"%.2f".format(temperature)}) " +
                "Probabilidades: ${probabilities.entries.joinToString {
                    "${it.key}=${"%.2f".format(it.value*100)}%"
                }}")

        // Seleciona ação baseada nas probabilidades
        val randomValue = Random.nextDouble()
        var cumulative = 0.0

        for ((action, prob) in probabilities) {
            cumulative += prob
            if (randomValue <= cumulative) {
                return action
            }
        }

        return possibleActions.random()
    }

    private fun isStateWellExplored(stateKey: String): Boolean {
        val stateEntries = qTable[stateKey] ?: return false
        val totalVisits = stateEntries.values.sumOf { abs(it).toInt() }
        val distinctActions = stateEntries.count { it.value != 0.0 }

        return totalVisits > 10 && distinctActions > 3
    }

    fun logExplorationStatus() {
        val wellExploredStates = qTable.count { isStateWellExplored(it.key) }
        val totalStates = qTable.size

        Log.d("QLearning", "📊 Status de Exploração: " +
                "Estados bem explorados: $wellExploredStates/$totalStates | " +
                "Taxa de exploração: ${"%.2f".format(explorationRate*100)}%")
    }

}