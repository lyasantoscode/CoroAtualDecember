import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileWriter
import java.io.PrintWriter

class LogHelper(private val context: Context) {

    private val fileName = "logs_qlearning.csv"

    fun salvarLog(
        timestamp: Long, localizacao: String, luz: Float, brilho: Int, volume: Int,
        acao: String, recompensa: Float, proximoEstado: String, volumeSalvo: String, brilhoSalvo: String
    ) {
        val luzCorrigida = if (luz == -1.0f) {
            Log.w("LogHelper", "⚠ Luz ambiente não disponível, usando valor padrão 0.0")
            0.0f
        } else {
            luz
        }
        val file = File(context.filesDir, fileName)
        val isNewFile = !file.exists()

        try {
            val fileWriter = FileWriter(file, true)
            val printWriter = PrintWriter(fileWriter)

            if (isNewFile) {
                printWriter.println("Timestamp,Localizacao,Luz_Ambiente,Brilho_Ajustado,Volume_Ajustado,Ação,Recompensa,Proximo_Estado,Preferencia_Volume,Preferencia_Brilho,Descrição")
            }

            val descricao = when {
                volumeSalvo != "N/A" && brilhoSalvo != "N/A" -> "Ajustou Volume: $volumeSalvo | Ajustou Brilho: $brilhoSalvo"
                volumeSalvo != "N/A" -> "Ajustou Volume: $volumeSalvo"
                brilhoSalvo != "N/A" -> "Ajustou Brilho: $brilhoSalvo"
                else -> "Não houve ajuste"
            }

            // 🔥 Alteração crucial: Usar luzCorrigida ao invés de luz
            printWriter.println("\"$timestamp\",\"$localizacao\",\"$luzCorrigida\",\"$brilho\",\"$volume\",\"$acao\",\"$recompensa\",\"$proximoEstado\",\"$volumeSalvo\",\"$brilhoSalvo\",\"$descricao\"")

            printWriter.flush()
            printWriter.close()
            Log.d("LogHelper", "✅ Log salvo com luz ambiente corrigida: $luzCorrigida")
        } catch (e: Exception) {
            Log.e("LogHelper", "Erro ao salvar log", e)
            e.printStackTrace()
        }
    }
}