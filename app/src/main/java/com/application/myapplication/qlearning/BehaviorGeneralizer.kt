import android.content.Context
import android.util.Log
import com.application.myapplication.qlearning.getLightCluster

object BehaviorGeneralizer {
    private val brightnessCache = mutableMapOf<String, Pair<Int, Long>>()
    private const val CACHE_DURATION_MS = 60000 // 1 minuto
    private const val DECAY_TIME_MS = 30L * 24 * 60 * 60 * 1000 // 30 dias

    fun getDominantBrightness(
        context: Context,
        stateBase: String,
        confidenceThreshold: Double = 0.8
    ): Int? {
        Log.d("DEBUG_PREF_BUSCA", "🔍 Buscando com state: $stateBase")

        // Verificação de cache
        brightnessCache[stateBase]?.let { (value, timestamp) ->
            if (System.currentTimeMillis() - timestamp < CACHE_DURATION_MS) {
                Log.d("BehaviorGeneralizer", "⚡ Retornando valor em cache para $stateBase: $value")
                return value
            }
        }

        val sharedPrefs = context.getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
        val allBrilhoValues = mutableMapOf<Int, Int>()
        var total = 0

        val basePrefix = stateBase.substringBeforeLast("-")
        val now = System.currentTimeMillis()

        // Só pega as chaves recentes (dentro do DECAY_TIME_MS)
        val relevantKeys = sharedPrefs.all.keys.filter { key ->
            key.startsWith(basePrefix) &&
                    key.endsWith("Ajustar_Brilho") &&
                    sharedPrefs.getLong("${key}_timestamp", 0) > now - DECAY_TIME_MS
        }
        Log.d("DEBUG_PREF_BUSCA", "🔑 Chaves encontradas: $relevantKeys")
        relevantKeys.forEach { key ->
            sharedPrefs.getInt(key, -1).takeIf { it != -1 }?.let { value ->
                allBrilhoValues[value] = allBrilhoValues.getOrDefault(value, 0) + 1
                total++
            }
        }

        /*if (total == 0) {
            Log.d("BehaviorGeneralizer", "🔍 Nenhum dado encontrado para estado base: $stateBase")
            return checkClusterFallback(context, stateBase, confidenceThreshold)
        }*/

        // --- SUBSTITUIR POR APENAS ESTE BLOCO --- // AS 14:16 DIA 01
        if (total == 0) {
            Log.d("BehaviorGeneralizer", "🔍 Nenhum dado encontrado para estado base: $stateBase")

            // Nova lógica para criar entrada inicial baseada no nível de luz
            val lightLevel = stateBase.split("-").getOrNull(3)?.toFloatOrNull() ?: run {
                Log.d("BehaviorGeneralizer", "⚠️ Formato de estado inválido: $stateBase")
                return checkClusterFallback(context, stateBase, confidenceThreshold)
            }

            val initialValue = when {
                lightLevel > 50f -> 70  // Ambiente claro → brilho alto
                lightLevel > 20f -> 50  // Ambiente médio → brilho moderado
                else -> 30              // Ambiente escuro → brilho baixo
            }

            Log.d("BehaviorGeneralizer", "✨ Criando valor inicial: $initialValue% para luz ${"%.1f".format(lightLevel)} lux")
            return initialValue
        }
        // --- FIM DO BLOCO SUBSTITUÍDO --- //

        // 🆕 Cálculo da média ponderada
        val weightedSum = allBrilhoValues.entries.sumOf { (value, count) -> value * count }
        val weightedAvg = weightedSum / total
        val brightness = weightedAvg.toInt()

        Log.d("BehaviorGeneralizer", "✅ Brilho médio ponderado encontrado: $brightness (com $total amostras recentes)")

        brightnessCache[stateBase] = Pair(brightness, now)
        return brightness
    }

    private fun checkClusterFallback(
        context: Context,
        stateBase: String,
        confidenceThreshold: Double
    ): Int? {
        val parts = stateBase.split("-")
        if (parts.size < 4) return null

        val lightLevel = parts[3].toFloatOrNull() ?: return null
        val cluster = lightLevel.getLightCluster()

        val sharedPrefs = context.getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
        val clusterValues = mutableMapOf<Int, Int>()
        var clusterTotal = 0
        val now = System.currentTimeMillis()

        sharedPrefs.all.forEach { (key, value) ->
            if (key.contains("Cluster_$cluster") && key.endsWith("Ajustar_Brilho") && value is Int) {
                // Aplica também o decay no fallback
                val timestamp = sharedPrefs.getLong("${key}_timestamp", 0)
                if (timestamp > now - DECAY_TIME_MS) {
                    clusterValues[value] = clusterValues.getOrDefault(value, 0) + 1
                    clusterTotal++
                }
            }
        }

        if (clusterTotal > 0) {
            val weightedSum = clusterValues.entries.sumOf { (value, count) -> value * count }
            val weightedAvg = weightedSum / clusterTotal
            val clusterBrightness = weightedAvg.toInt()

            Log.d("BehaviorGeneralizer", "📊 Brilho médio ponderado por cluster ($cluster): $clusterBrightness (com $clusterTotal amostras recentes)")
            brightnessCache[stateBase] = Pair(clusterBrightness, now)
            return clusterBrightness
        }

        return null
    }
}
