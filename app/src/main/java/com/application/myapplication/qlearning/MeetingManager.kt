package com.application.myapplication.qlearning
import android.Manifest
import android.app.NotificationManager

import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.provider.CalendarContract
import android.util.Log
import androidx.core.content.ContextCompat
import com.application.myapplication.qlearning.ActionExecutor


import java.text.SimpleDateFormat
import java.util.*

class MeetingManager(private val context: Context, private val actionExecutor: ActionExecutor, private val qLearningAgent: QLearningAgent) { //adicionado private val qLearningAgent: QLearningAgent hoje as 22:04 dia 26

    private var ultimaVerificacao: Long = 0
    private val intervaloVerificacao = 5 * 60 * 1000 // 5 minutos entre verificações

    fun verificarReuniaoAtual() {
        val agora = System.currentTimeMillis()

        // 🔹 Verifica se a permissão foi concedida antes de acessar o calendário
        if (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_CALENDAR
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            Log.e(
                "MeetingManager",
                "❌ Permissão de leitura do calendário não concedida! Abortando verificação."
            )
            return
        }

        // Evita chamadas muito frequentes
        if (agora - ultimaVerificacao < intervaloVerificacao) {
            Log.d("MeetingManager", "⏳ Aguardando próximo intervalo para verificação...")
            return
        }
        ultimaVerificacao = agora

        Log.d("MeetingManager", "🔍 Iniciando verificação de reuniões...")

        val calendarId = getPrimaryCalendarId() ?: run {
            Log.e("MeetingManager", "❌ Nenhum calendário disponível.")
            return
        }

        Log.d("MeetingManager", "📅 Usando calendário ID: $calendarId")

        val startOfDay = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val endOfDay = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
        }.timeInMillis

        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().apply {
            android.content.ContentUris.appendId(this, startOfDay)
            android.content.ContentUris.appendId(this, endOfDay)
        }.build()


        val cursor = context.contentResolver.query(
            uri,
            arrayOf(
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END
            ),

            /*  "${CalendarContract.Instances.CALENDAR_ID} = ? AND ${CalendarContract.Instances.BEGIN} <= ? AND ${CalendarContract.Instances.END} >= ?",
              arrayOf(calendarId.toString(), agora.toString(), agora.toString()),*/

            "${CalendarContract.Instances.CALENDAR_ID} = ? AND ${CalendarContract.Instances.BEGIN} <= ? AND ${CalendarContract.Instances.END} >= ?",
            arrayOf(
                calendarId.toString(),
                (agora + 5 * 60 * 1000).toString(), // Início da reunião está até 5min no futuro
                agora.toString()                   // E ainda não terminou
            ),

            null

        )


        cursor?.use {
            if (it.moveToFirst()) {
                val titulo = it.getString(0) ?: "Reunião"
                val inicio = it.getLong(1)
                val fim = it.getLong(2)

                val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                Log.d(
                    "MeetingManager",
                    "📌 Reunião detectada: $titulo | ${sdf.format(Date(inicio))} - ${
                        sdf.format(Date(fim))
                    }"
                )

                //   if (inicio - agora <= 5 * 60 * 1000 && agora < fim) {  //Isso só entra se faltam até 5 minutos, mas não antecipa se ainda faltam mais
                val cincoMinAntes = 5 * 60 * 1000

// 1. Se estiver dentro dos 5 minutos antes da reunião começar
                if (agora in (inicio - cincoMinAntes)..inicio) {
                    if (!emReuniao || fimAtualDaReuniao != fim) {
                        emReuniao = true
                        fimAtualDaReuniao = fim
                        Log.d("MeetingManager", "📣 Mostrando notificação para modo silencioso...")


                        val notification = NotificationHelper.createMeetingNotification(context)
                        val notificationManager =
                            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        notificationManager.notify(2, notification)

                        // ⏱️ Agenda restauração automática para 1 min após término
                        val handler = android.os.Handler(android.os.Looper.getMainLooper())
                        handler.postDelayed({
                            if (emReuniao && System.currentTimeMillis() > fimAtualDaReuniao) {
                                Log.d("MeetingManager", "⏱️ Atraso de 1 min após fim → Restaurando estado agora.")
                                emReuniao = false
                                fimAtualDaReuniao = 0
                                restaurarVolume()
                            }
                        }, (fimAtualDaReuniao - System.currentTimeMillis()) + 60_000)

                    } else {
                        Log.d("MeetingManager", "🔕 Notificação já foi mostrada.")
                    }
                }
// 2. Se a reunião já começou e está em andamento
                else if (agora in inicio..fim) {
                    if (!emReuniao || fimAtualDaReuniao != fim) {
                        emReuniao = true
                        fimAtualDaReuniao = fim
                        Log.d("MeetingManager", "🔇 Reunião em andamento. Silenciando volume automaticamente.")
                        silenciarVolume()
                    }
                }



                // 🔁 Verifica se a reunião terminou
                if (emReuniao && agora > fimAtualDaReuniao) {
                    Log.d("MeetingManager", "✅ Reunião terminou. Restaurando estado...")
                    emReuniao = false
                    fimAtualDaReuniao = 0
                    restaurarVolume()
                } else {
                    Log.d("MeetingManager", "🕒 Reunião ainda em andamento ou nenhuma mudança detectada.")
                }


            } else {
                if (emReuniao) {
                    Log.d(
                        "MeetingManager",
                        "✅ Reunião finalizada (cursor vazio). Restaurando volume..."
                    )
                    emReuniao = false
                    fimAtualDaReuniao = 0
                    restaurarVolume()
                } else {
                    Log.d("MeetingManager", "✅ Nenhuma reunião no momento.")
                }
            }
        }
    }


    private fun silenciarVolume() {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        volumeAntesReuniao = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)

        Log.d("MeetingManager", "🔇 Silenciando volume (anterior: $volumeAntesReuniao)")

        val stateManager = StateManager(context)
        val currentState = StateBuilder.buildStateKey(
            brightness = stateManager.getBrightness(),
            volume = stateManager.getVolume(),
            ringMode = stateManager.getRingMode(),
            rawLightLevel = stateManager.getLightLevel().toFloat().toSafeLightLevel(),
            location = stateManager.getCurrentLocationId()?.toString() ?: "Desconhecido",
            temReuniao = true, // Estamos em reunião
            context = context
        )

        // ✨ Nova ação: escolher ação de reunião
        val acoesPossiveis = if (stateManager.isFoneConectado()) {
            listOf("BaixarVolume", "NenhumaAcao", "AumentarVolumeComFone")
        } else {
            listOf("BaixarVolume", "NenhumaAcao")
        }
        val acaoEscolhida = qLearningAgent.chooseAction(currentState, acoesPossiveis)

        when (acaoEscolhida) {
            "BaixarVolume" -> {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, AudioManager.FLAG_REMOVE_SOUND_AND_VIBRATE)
                Log.d("MeetingManager", "🔇 Volume silenciado (0%)")
            }
            "NenhumaAcao" -> {
                Log.d("MeetingManager", "🚫 Nenhuma ação de volume aplicada.")
            }
            "AumentarVolumeComFone" -> {
                val volumeModerado = (audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) * 0.3).toInt()
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, volumeModerado, AudioManager.FLAG_PLAY_SOUND)
                Log.d("MeetingManager", "🎧 Volume aumentado para $volumeModerado% (com fone conectado)")
            }
        }

        val volumeAtualSistema = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        Log.d("MeetingManager", "✅ Volume ajustado para: $volumeAtualSistema")

        UserPreferences.savePreference(currentState, "Ajustar_Volume", volumeAtualSistema)
        Log.d("MeetingManager", "💾 Preferência de volume $volumeAtualSistema salva para estado: $currentState")

        qLearningAgent.updateQTable(currentState, acaoEscolhida, currentState, 5.0f)
        qLearningAgent.saveQTable()
    }

    private fun restaurarVolume() {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val volumeRestaurar = if (volumeAntesReuniao > 0) volumeAntesReuniao else 5

        Log.d("MeetingManager", "🔊 Restaurando volume para $volumeRestaurar")
        audioManager.setStreamVolume(
            AudioManager.STREAM_MUSIC,
            volumeRestaurar,
            AudioManager.FLAG_SHOW_UI
        )

        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
        Log.d("MeetingManager", "🔔 Modo silencioso desativado (ringerMode normal)")

        val volumeAtual = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        Log.d("MeetingManager", "✅ Volume restaurado para: $volumeAtual")

        val stateManager = StateManager(context)
        val currentState = StateBuilder.buildStateKey(
            brightness = stateManager.getBrightness(),
            volume = volumeAtual,
            ringMode = stateManager.getRingMode(),
            rawLightLevel = stateManager.getLightLevel().toFloat().toSafeLightLevel(),
            location = stateManager.getCurrentLocationId()?.toString() ?: "Desconhecido",
            temReuniao = false, // Não estamos mais em reunião
            context = context
        )

        UserPreferences.savePreference(currentState, "Ajustar_Volume", volumeAtual)
        Log.d("MeetingManager", "💾 Preferência de volume $volumeAtual salva para estado: $currentState")

        qLearningAgent.updateQTable(currentState, "Ajustar_Volume", currentState, 5.0f)
        qLearningAgent.saveQTable()
    }

    private fun getPrimaryCalendarId(): Long? {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.IS_PRIMARY,
            CalendarContract.Calendars.VISIBLE
        )

        var cursor = context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            "${CalendarContract.Calendars.IS_PRIMARY} = 1 AND ${CalendarContract.Calendars.VISIBLE} = 1",
            null,
            null
        )

        cursor?.use {
            if (it.moveToFirst()) {
                val calendarId = it.getLong(0)
                Log.d("MeetingManager", "✅ Usando calendário primário visível: ID: $calendarId")
                return calendarId
            }


        }

        // Caso não haja um calendário primário, pega qualquer visível
        cursor = context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            "${CalendarContract.Calendars.VISIBLE} = 1",
            null,
            null
        )

        cursor?.use {
            if (it.moveToFirst()) {
                val calendarId = it.getLong(0)
                Log.d("MeetingManager", "⚠️ Nenhum calendário primário! Usando primeiro calendário visível: ID: $calendarId")
                return calendarId
            }
        }

        Log.e("MeetingManager", "❌ Nenhum calendário visível encontrado.")
        return null
    }

    companion object {

        var emReuniao: Boolean = false
        var fimAtualDaReuniao: Long = 0
        var volumeAntesReuniao: Int = 5
    }



}
