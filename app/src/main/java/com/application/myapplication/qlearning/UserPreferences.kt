package com.application.myapplication.qlearning

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import kotlin.math.abs
import kotlin.math.exp

object UserPreferences {
    private lateinit var sharedPreferences: SharedPreferences
    private const val PREF_VOLUME_REUNIAO = "volume_preferido_reuniao"

    var ultimaMudancaManual: Long = 0
    var ultimaMudancaAutomatica: Long = 0

    private const val MAX_CORRECOES = 3

    // Inicializa as preferências
    fun init(context: Context) {
        sharedPreferences = context.getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
    }

    // Salva uma preferência inteira, como volume ou brilho
    fun savePreference(key: String, action: String, value: Int) {
        val fullKey = "$key-$action"
        val valorSalvoAnterior = sharedPreferences.getInt(fullKey, -1)

        if (valorSalvoAnterior != -1 && kotlin.math.abs(valorSalvoAnterior - value) < 5) {
            Log.d(
                "UserPreferences",
                "🔁 Ignorando salvamento: valor $value próximo do anterior $valorSalvoAnterior"
            )
            return
        }

        sharedPreferences.edit().putInt(fullKey, value).apply()
        Log.d("UserPreferences", "💾 Salvou: $fullKey = $value")
    }

    // Recupera uma preferência inteira
    fun getPreference(key: String, action: String): Int? {
        val fullKey = "$key-$action"
        return if (sharedPreferences.contains(fullKey)) {
            sharedPreferences.getInt(fullKey, -1)
        } else null
    }

    // Salva o volume preferido durante reunião
    fun setPreferredVolumeForMeeting(volume: Int) {
        sharedPreferences.edit().putInt(PREF_VOLUME_REUNIAO, volume).apply()
        Log.d("UserPreferences", "💾 Volume preferido para reunião salvo: $volume")
    }

    // Recupera o volume preferido durante reunião
    fun getPreferredVolumeForMeeting(): Int? {
        return if (sharedPreferences.contains(PREF_VOLUME_REUNIAO)) {
            sharedPreferences.getInt(PREF_VOLUME_REUNIAO, 0)
        } else {
            null
        }
    }

    // Salva uma preferência booleana (exemplo para "temReuniao")
    fun saveBooleanPreference(key: String, value: Boolean) {
        sharedPreferences.edit().putBoolean(key, value).apply()
        Log.d("UserPreferences", "💾 Salvou boolean: $key = $value")
    }

    // Recupera uma preferência booleana
    fun getBooleanPreference(key: String, defaultValue: Boolean = false): Boolean {
        return sharedPreferences.getBoolean(key, defaultValue)
    }

    // Marca a última mudança manual
    fun marcarMudancaManual() {
        ultimaMudancaManual = System.currentTimeMillis()
        sharedPreferences.edit().putLong("ultima_mudanca_manual", ultimaMudancaManual).apply()
    }

    // Verifica se houve uma mudança manual recente (dentro de 30 segundos)
    fun foiAjustadoManualRecentemente(): Boolean {
        val ultima = sharedPreferences.getLong("ultima_mudanca_manual", 0)
        val segundos = (System.currentTimeMillis() - ultima) / 1000
        val bloqueado = segundos < 30
        Log.d(
            "UserPreferences", if (bloqueado) {
                "⏳ Bloqueado: ajuste manual recente há $segundos segundos."
            } else {
                "✅ Liberação: ajuste manual já tem $segundos segundos."
            }
        )
        return bloqueado
    }

//adicionado para fim de teste as 19:06 dia 28
    fun isManualAdjustmentProtected(): Boolean {
        return (System.currentTimeMillis() - ultimaMudancaManual) < 30000L // 30s de proteção

    }


    // Marca a última mudança automática
    fun marcarMudancaAutomatica() {
        ultimaMudancaAutomatica = System.currentTimeMillis()
        sharedPreferences.edit().putLong("ultima_mudanca_automatica", ultimaMudancaAutomatica)
            .apply()
        Log.d("UserPreferences", "📍 marcou mudança automática em: $ultimaMudancaAutomatica")
    }

    // Verifica se houve uma mudança automática recente (dentro de 10 segundos)
    fun foiAjustadoAutomaticamenteRecentemente(): Boolean {
        val ultima = sharedPreferences.getLong("ultima_mudanca_automatica", 0)
        val segundos = (System.currentTimeMillis() - ultima) / 1000
        val bloqueado = segundos < 10
        Log.d(
            "UserPreferences", if (bloqueado) {
                "⏳ Bloqueado: ação automática recente há $segundos segundos."
            } else {
                "✅ Liberação: última ação automática foi há $segundos segundos."
            }
        )
        return bloqueado
    }

    // Recupera o brilho para um nível de luz específico
    fun getBrightnessForLightLevel(lightLevel: Int): Int? {
        val arredondado = (lightLevel / 10) * 10
        val key = "Luz_${arredondado}-Ajustar_Brilho"
        return if (sharedPreferences.contains(key)) {
            sharedPreferences.getInt(key, -1).takeIf { it != -1 }
        } else {
            null
        }
    }

    //adicionadonhoje a 20:50 as 23 dia
    fun shouldAdjustBrightness(currentBrightness: Int, preferredBrightness: Int): Boolean {
        val threshold = 5 // Tolerância para ajustes
        return kotlin.math.abs(currentBrightness - preferredBrightness) > threshold
    }


    // Atualizado: Registra correção manual + salva o timestamp também
    fun registrarCorrecaoManual(estado: String) {
        val chaveContagem = "correcao_$estado"
        val chaveTempo = "correcao_${estado}_time"

        val contagemAtual = sharedPreferences.getInt(chaveContagem, 0)
        val novaContagem = contagemAtual + 1

        sharedPreferences.edit()
            .putInt(chaveContagem, novaContagem)
            .putLong(chaveTempo, System.currentTimeMillis())
            .apply()

        Log.d("UserPreferences", "🔁 Correção manual registrada para $estado (nova contagem: $novaContagem)")
    }



    // Calcula a contagem com decaimento exponencial parametrizado
    fun getCorrecaoManualCount(estado: String, halfLifeDays: Double = 5.0): Int {
        val chaveContagem = "correcao_$estado"
        val chaveTempo = "correcao_${estado}_time"

        val total = sharedPreferences.getInt(chaveContagem, 0)
        val lastUpdate = sharedPreferences.getLong(chaveTempo, 0)

        if (lastUpdate == 0L || total == 0) return total

        val diasPassados = (System.currentTimeMillis() - lastUpdate).toDouble() / (24 * 60 * 60 * 1000)
        val lambda = kotlin.math.ln(2.0) / halfLifeDays  // Constante de decaimento para meia-vida
        val decaimento = exp(-lambda * diasPassados)

        val resultado = (total * decaimento).toInt()
        Log.d("UserPreferences", "📉 Correção decaída para $estado: $resultado após $diasPassados dias (half-life: $halfLifeDays)")
        return resultado
    }


    // Atualizado: lógica mais flexível para "muitas correções"
    fun estadoTemMuitasCorrecao(estado: String): Boolean {
        val count = getCorrecaoManualCount(estado)  // ou ajuste o halfLife aqui se quiser
        val threshold = when {
            count > 10 -> 3 // Se o estado é muito ativo, aceita mais correções
            else -> MAX_CORRECOES
        }
        val resultado = count >= threshold

        Log.d("UserPreferences", if (resultado) {
            "🚫 Estado $estado bloqueado após $count correções (limite: $threshold)."
        } else {
            "📊 Estado $estado ainda ativo com $count correções (limite: $threshold)."
        })
        return resultado
    }


    // Reseta a contagem de correções manuais para um estado
    fun resetarCorrecaoManual(estado: String) {
        sharedPreferences.edit().remove("correcao_$estado").apply()
        Log.d("UserPreferences", "🔄 Correções manuais resetadas para $estado")
    }

    // Recupera o brilho para um cluster de luz
    fun getBrightnessForLightCluster(cluster: String): Int? {
        val key = "Cluster_$cluster-Ajustar_Brilho"
        return if (sharedPreferences.contains(key)) {
            sharedPreferences.getInt(key, -1).takeIf { it != -1 }
        } else {
            null
        }
    }

    // Salva o brilho para um cluster de luz
    fun saveBrightnessForCluster(cluster: String, brightness: Int) {
        val key = "CLUSTER_$cluster-Ajustar_Brilho"

        // Só salva se for uma mudança significativa (>5 unidades)
        val current = sharedPreferences.getInt(key, -1)
        if (current == -1 || abs(current - brightness) >= 5) {
            sharedPreferences.edit().putInt(key, brightness).apply()
            Log.d("UserPreferences", "💾 Brilho salvo no cluster $cluster: $brightness")
        }
    }

    /**
     * Obtém o brilho recomendado para o nível de luz atual considerando todos os níveis de persistência
     */
    fun getRecommendedBrightness(lightLevel: Int): Int? {
        // 1. Tenta obter do nível exato de luz
        getBrightnessForLightLevel(lightLevel)?.let { return it }

        // 2. Tenta obter do cluster (faixa de 50 lux)
        val cluster = (lightLevel / 50) * 50
        getBrightnessForLightCluster(cluster.toString())?.let { return it }

        // 3. Tenta encontrar o nível mais próximo salvo
        val savedLevels = getSavedLightLevels()
        if (savedLevels.isNotEmpty()) {
            val closestLevel = savedLevels.minByOrNull { abs(it - lightLevel) }!!
            return getBrightnessForLightLevel(closestLevel)
        }

        return null
    }

    fun getBoolean(key: String): Boolean {
        return sharedPreferences.getBoolean(key, false)  // Retorna false se a chave não existir
    }

    //adicionado hoje 10:29 dia 25
    // Verifica se deve aplicar ajuste automático de brilho
    fun shouldApplyAutomaticAdjustment(context: Context, currentBrightness: Int, idealBrightness: Int): Boolean {
        if (foiAjustadoManualRecentemente()) {
            Log.d("UserPreferences", "⚠️ Ajuste manual recente — ignorando ajuste automático.")
            return false
        }

        if (!shouldAdjustBrightness(currentBrightness, idealBrightness)) {
            Log.d("UserPreferences", "🔍 Diferença de brilho pequena — sem necessidade de ajuste.")
            return false
        }

        savePreferenceWithDelay(context, "brilho", "ajuste", idealBrightness)
        return true
    }


    // Adicione isso em UserPreferences.kt
    fun hasPersistentPreference(state: String): Boolean {
        val parts = state.split("-")
        if (parts.size < 4) return false

        val lightLevel = parts.getOrNull(3)?.toIntOrNull() ?: return false
        val brightnessPref = getBrightnessForLightLevel(lightLevel)

        return brightnessPref != null && getCorrecaoManualCount(state) >= 2
    }


    /**
     * Salva o brilho para um nível específico de luz (agrupado em faixas de 10 lux)
     */
    fun saveBrightnessForLightLevel(lightLevel: Int, brightness: Int) {
        require(lightLevel >= 0) { "Light level cannot be negative" }
        require(brightness in 0..255) { "Brightness must be between 0-255" }

        val roundedLight = (lightLevel / 10) * 10
        val key = "Luz_${roundedLight}-Ajustar_Brilho"

        // Verifica se já existe e se a diferença é significativa
        val current = sharedPreferences.getInt(key, -1)
        if (current == -1 || abs(current - brightness) >= 5) {
            sharedPreferences.edit().putInt(key, brightness).apply()
            Log.d("UserPreferences", "💾 Brilho salvo para $roundedLight lux: $brightness")
        }
    }
    /**
     * Obtém todos os níveis de luz com preferências salvas
     */
    fun getSavedLightLevels(): List<Int> {
        return sharedPreferences.all.keys
            .filter { it.startsWith("Luz_") && it.endsWith("-Ajustar_Brilho") }
            .mapNotNull {
                it.removePrefix("Luz_").removeSuffix("-Ajustar_Brilho").toIntOrNull()
            }
    }

    /**
     * Limpa preferências conflitantes com o novo valor de brilho
     */
    fun clearConflictingBrightnessPreferences(newBrightness: Int, lightLevel: Int) {
        val roundedLight = (lightLevel / 10) * 10
        val cluster = (lightLevel / 50) * 50

        sharedPreferences.all.entries.forEach { entry ->
            when {
                // Remove preferências específicas conflitantes
                entry.key.startsWith("Luz_") && abs(entry.value as? Int ?: 0 - newBrightness) > 30 -> {
                    sharedPreferences.edit().remove(entry.key).apply()
                    Log.d("UserPreferences", "🧹 Removida preferência conflitante: ${entry.key}")
                }

                // Atualiza o cluster se necessário
                entry.key == "CLUSTER_$cluster-Ajustar_Brilho" -> {
                    saveBrightnessForCluster("CLUSTER_$cluster", newBrightness)
                }
            }
        }
    }

    fun savePreferenceWithDelay(context: Context, key: String, action: String, value: Int, delayMillis: Long = 3000L) {
        val fullKey = "$key-$action"
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            val foiCorrigido = foiAjustadoManualRecentemente()
            if (!foiCorrigido) {
                val atual = sharedPreferences.getInt(fullKey, -1)
                if (atual == -1 || abs(atual - value) >= 5) {
                    sharedPreferences.edit().putInt(fullKey, value).apply()
                    Log.d("UserPreferences", "💾 (Delay) Salvou $fullKey = $value")
                } else {
                    Log.d("UserPreferences", "🔁 (Delay) Ignorado: valor $value próximo do anterior $atual")
                }
            } else {
                Log.d("UserPreferences", "❌ (Delay) Salvamento ignorado: correção manual detectada")
            }
        }, delayMillis)
    }
    // Recupera preferência específica de brilho para o estado completo
    fun getPreferredBrightness(stateKey: String): Int? {
        val fullKey = "$stateKey-Ajustar_Brilho"
        return if (sharedPreferences.contains(fullKey)) {
            val value = sharedPreferences.getInt(fullKey, -1)
            if (value != -1) value else null
        } else {
            null
        }
    }


}