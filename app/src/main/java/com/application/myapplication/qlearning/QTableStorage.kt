package com.application.myapplication.qlearning

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.FileReader
import java.io.FileWriter

class QTableStorage(private val context: Context) {

    private val fileName = "q_table_data.json"

    fun save(qTable: Map<String, Map<String, Double>>) {
        try {
            val file = File(context.filesDir, fileName)
            val json = Gson().toJson(qTable)
            FileWriter(file).use { it.write(json) }

            Log.d("QTableStorage", "✅ Q-Table salva com sucesso em: ${file.absolutePath}")
        } catch (e: Exception) {
            Log.e("QTableStorage", "❌ Erro ao salvar Q-Table: ${e.message}")
        }
    }

    fun load(): MutableMap<String, MutableMap<String, Double>> {
        val qTable = mutableMapOf<String, MutableMap<String, Double>>()
        try {
            val file = File(context.filesDir, fileName)
            if (file.exists()) {
                FileReader(file).use { reader ->
                    val type = object : TypeToken<MutableMap<String, MutableMap<String, Double>>>() {}.type
                    val loaded = Gson().fromJson<MutableMap<String, MutableMap<String, Double>>>(reader, type)
                    qTable.putAll(loaded)
                }
                Log.d("QTableStorage", "📥 Q-Table carregada com sucesso de: ${file.absolutePath}")
            } else {
                Log.d("QTableStorage", "📂 Arquivo $fileName ainda não existe, iniciando Q-Table vazia.")
            }
        } catch (e: Exception) {
            Log.e("QTableStorage", "❌ Erro ao carregar Q-Table: ${e.message}")
        }
        return qTable
    }
}