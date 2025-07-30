package com.application.myapplication

import LogHelper
import android.Manifest
import android.app.NotificationManager
import android.content.Context

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.application.myapplication.qlearning.ActionExecutor
import com.application.myapplication.qlearning.ContextService
import com.application.myapplication.qlearning.LearningService
import com.application.myapplication.qlearning.LightSensorManager
import com.application.myapplication.qlearning.LocationManagerHelper
import com.application.myapplication.qlearning.MeetingManager
import com.application.myapplication.qlearning.QLearningAgent
import com.application.myapplication.qlearning.RewardSystem
import com.application.myapplication.qlearning.StateBuilder
import com.application.myapplication.qlearning.StateManager
import com.application.myapplication.qlearning.UserPreferences
import com.application.myapplication.qlearning.toSafeLightLevel

class MainActivity : AppCompatActivity() {

    private lateinit var stateManager: StateManager
    private lateinit var qLearningAgent: QLearningAgent
    private lateinit var actionExecutor: ActionExecutor
    private lateinit var meetingManager: MeetingManager

    private var previousBrightness = 0
    private var previousVolume = 0

    private lateinit var lightSensorManager: LightSensorManager

    private lateinit var locationHelper: LocationManagerHelper



    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        Log.d("MainActivity", "🟢 Iniciando MainActivity...")
        // 1. Inicialize o StateManager primeiro
        stateManager = StateManager(this)


        //  2   qLearningAgent = QLearningAgent(this) // Passamos o contexto para o QLearningAgent
        qLearningAgent = QLearningAgent.getInstance(this, stateManager) // ✅ Usa o mesmo stateManager com sensor já funcionando!


        actionExecutor = ActionExecutor(this, LogHelper(this), stateManager)
        lightSensorManager = LightSensorManager(this, actionExecutor)

        // Inicializa as preferências do usuário ANTES de qualquer chamada
        UserPreferences.init(this)

        locationHelper = LocationManagerHelper.getInstance(this)

        // 🔥 Inicializar MeetingManager (IMPORTANTE)
        //   meetingManager = MeetingManager(this, actionExecutor)
        meetingManager = MeetingManager(this, actionExecutor, qLearningAgent)  //adiconei as 23:28 dia 26

       // lightSensorManager = LightSensorManager(this, actionExecutor)  //sensor inicial apenas uma vez teste

        lightSensorManager.register() // 👈 Registre o sensor aqui
        lightSensorManager.setOnFirstValidReadingListener {
            Log.d("MainActivity", "✅ Luz válida recebida! Iniciando simulação...")
            simulateQLearning()
        }

        // Iniciar o serviço de aprendizado
        val serviceIntent = Intent(this, LearningService::class.java)
        startService(serviceIntent)

        val contextServiceIntent = Intent(this, ContextService::class.java)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(contextServiceIntent)
        } else {
            startService(contextServiceIntent)
        }


        // Verificar e solicitar permissões
        requestPermissions()

        // ✅ Após conceder a permissão do calendário, verificar reuniões automaticamente
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED) {
            Log.d("MainActivity", "✅ Permissão do calendário já concedida, verificando reuniões...")
            meetingManager.verificarReuniaoAtual()
        }

    }

    private fun requestPermissions() {
        requestWriteSettingsPermission()
        requestLocationPermission()
        requestCalendarPermission()
        requestNotificationPermission()
        requestDndPermission() // ✅ <- novo aqui
        checkDoNotDisturbPermission()

    }


    fun requestWriteSettingsPermission() {
        if (!Settings.System.canWrite(this)) {
            val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS)
            intent.data = Uri.parse("package:$packageName")
            startActivity(intent)
            Toast.makeText(this, "Ative a permissão para modificar configurações!", Toast.LENGTH_LONG).show()
        }
    }

    private fun checkDoNotDisturbPermission() {
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            !notificationManager.isNotificationPolicyAccessGranted) {

            val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            startActivity(intent)

            Toast.makeText(this, "Ative o acesso ao modo Não Perturbe para o app funcionar corretamente!", Toast.LENGTH_LONG).show()
        }
    }

    private fun requestDndPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            if (!notificationManager.isNotificationPolicyAccessGranted) {
                val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                startActivity(intent)
                Toast.makeText(this, "Ative a permissão para controlar o modo silencioso!", Toast.LENGTH_LONG).show()
            }
        }
    }


    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    100
                )
            }
        }
    }



    // Função para solicitar a permissão
    fun requestLocationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {

                // Solicita a permissão ao usuário
                ActivityCompat.requestPermissions(this, arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ), 1)
            }
        }
    }

    private fun requestCalendarPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.READ_CALENDAR), 2)
        } else {
            Log.d("MainActivity", "✅ Permissão do calendário já concedida, chamando MeetingManager...")

            meetingManager.verificarReuniaoAtual()
        }
    }




    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == 100) {
            if ((grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED)) {
                Log.d("MainActivity", "✅ Permissão de notificação concedida!")
            } else {
                Log.e("MainActivity", "❌ Permissão de notificação negada!")
                Toast.makeText(this, "Permissão de notificação é necessária para alertas importantes", Toast.LENGTH_LONG).show()
            }
        }


        if (requestCode == 2) { // Código da permissão do calendário
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Log.d("MainActivity", "✅ Permissão do calendário concedida! Verificando reuniões...")
                meetingManager.verificarReuniaoAtual()
            } else {
                Log.e("MainActivity", "❌ Permissão do calendário negada pelo usuário!")
                Toast.makeText(this, "Permissão do calendário necessária para detectar reuniões!", Toast.LENGTH_LONG).show()
            }
        }
    }


    var noChangeCounter = 0 // Contador para detecção de aprendizado estabilizado

    private fun simulateQLearning() {
        val brightness = stateManager.getBrightness()
        val volume = stateManager.getVolume()
        val ringMode = stateManager.getRingMode()
        val lightLevel = stateManager.getLightLevel()
        val location = stateManager.getCurrentLocationId()?.toString() ?: "Desconhecido"
        val temReuniao = MeetingManager.emReuniao

        // Construção da chave usando StateBuilder
        val currentState = StateBuilder.buildStateKey(
            brightness = brightness,
            volume = volume,
            ringMode = ringMode,
            rawLightLevel = lightLevel,
            location = location,
            temReuniao = temReuniao,
            context = this
        )

        Log.d("QLearning", "Estado Atual -> $currentState")

        // Se o usuário mudou brilho ou volume, salvamos na UserPreferences
        if (stateManager.detectBrightnessChange(previousBrightness)) {
            UserPreferences.savePreference(currentState, "Ajustar_Brilho", brightness)
        }

        if (stateManager.detectVolumeChange(previousVolume)) {
            UserPreferences.savePreference(currentState, "Ajustar_Volume", volume)
        }

        // Atualiza os valores anteriores
        val previousBrightnessCopy = previousBrightness
        val previousVolumeCopy = previousVolume
        previousBrightness = brightness
        previousVolume = volume

        // Escolhe ação
        val possibleActions = listOf("AumentarBrilho", "DiminuirBrilho")
        val action = qLearningAgent.chooseAction(currentState, possibleActions)

        val actionValue = (50..200).random()
        actionExecutor.executeAction(action, actionValue)

        // Novo estado

        val newState = StateBuilder.buildStateKey(
            brightness = stateManager.getBrightness(),
            volume = stateManager.getVolume(),
            ringMode = stateManager.getRingMode(),
            rawLightLevel = stateManager.getLightLevel(),
            location = location,
            temReuniao = MeetingManager.emReuniao,  // <- usa valor mais atual
            context = this
        )


        // Calcula recompensa
        val reward = RewardSystem().getReward(
            brightness = stateManager.getBrightness(),
            volume = stateManager.getVolume(),
            ringMode = stateManager.getRingMode(),
            lightLevel = stateManager.getLightLevel().toSafeLightLevel().toFloat(),
            previousBrightness = previousBrightnessCopy,
            previousVolume = previousVolumeCopy
        )

        qLearningAgent.updateQTable(currentState, action, newState, reward)

        Log.d("QLearning", "Ação Executada: $action com valor $actionValue e recompensa $reward")
    }

    override fun onPause() {
        super.onPause()
        locationHelper.pararAtualizacaoLocalizacao()  // 🔹 Interrompe atualizações ao sair do app
    }
    override fun onResume() {
        super.onResume()
        locationHelper.iniciarAtualizacaoLocalizacao()  // 🔹 Retoma atualizações ao voltar ao app
    }

    override fun onDestroy() {
        super.onDestroy()
        stateManager.unregisterSensors()
    }


}