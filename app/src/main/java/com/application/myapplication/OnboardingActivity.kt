package com.application.myapplication

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.provider.Settings
import android.widget.Button
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class OnboardingActivity : AppCompatActivity() {

    private var etapa = 0

    private val permissoes = listOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.READ_CALENDAR,
        Manifest.permission.POST_NOTIFICATIONS // Apenas em API 33+
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_onboarding)

        val coroca = findViewById<ImageView>(R.id.imgCoroca)
        val texto = findViewById<TextView>(R.id.txtMensagem)
        val botao = findViewById<Button>(R.id.btnAvancar)
        val progresso = findViewById<ProgressBar>(R.id.progressoPermissoes)


        atualizarEtapa(texto, botao)

        botao.setOnClickListener {
            quandoClicar(texto, botao)
        }
    }

    private fun atualizarEtapa(txt: TextView, btn: Button) {
        when (etapa) {
            0 -> txt.text = "Precisamos da sua localização 📍"
            1 -> txt.text = "Permita acesso à sua agenda 📅"
            2 -> txt.text = "Quer receber notificações? 🔔"
            3 -> txt.text = "Vamos ativar o ajuste de brilho e som 🔆🔊"
            4 -> txt.text = "Permita controlar o modo silencioso 🔕"
            5 -> {
                txt.text = "Tudo pronto! Vamos começar 🚀"
                btn.text = "Iniciar"
            }
        }
    }

    private fun quandoClicar(txt: TextView, btn: Button) {
        when (etapa) {
            0, 1, 2 -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                    ContextCompat.checkSelfPermission(this, permissoes[etapa]) != PackageManager.PERMISSION_GRANTED
                ) {
                    ActivityCompat.requestPermissions(this, arrayOf(permissoes[etapa]), 100)
                } else {
                    etapa++
                    atualizarEtapa(txt, btn)
                }
            }
            3 -> {
                if (!Settings.System.canWrite(this)) {
                    val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS)
                    intent.data = Uri.parse("package:$packageName")
                    startActivity(intent)
                    Toast.makeText(this, "Ative a permissão e volte aqui", Toast.LENGTH_LONG).show()
                } else {
                    etapa++
                    atualizarEtapa(txt, btn)
                }
            }
            4 -> {
                val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                    !manager.isNotificationPolicyAccessGranted
                ) {
                    val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                    startActivity(intent)
                    Toast.makeText(this, "Ative o acesso e volte aqui", Toast.LENGTH_LONG).show()
                } else {
                    etapa++
                    atualizarEtapa(txt, btn)
                }
            }
            5 -> {
                startActivity(Intent(this, MainActivity::class.java))
                finish()
            }
        }
    }

    override fun onRequestPermissionsResult(reqCode: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(reqCode, perms, res)
        if (reqCode == 100 && res.isNotEmpty() && res[0] == PackageManager.PERMISSION_GRANTED) {
            etapa++
            val texto = findViewById<TextView>(R.id.txtMensagem)
            val botao = findViewById<Button>(R.id.btnAvancar)
            atualizarEtapa(texto, botao)
        }
    }
    override fun onResume() {
        super.onResume()
        val progresso = findViewById<ProgressBar>(R.id.progressoPermissoes)

        progresso.visibility = android.view.View.VISIBLE
        Handler(mainLooper).postDelayed({
            if (temTodasAsPermissoes()) {
                startActivity(Intent(this, MainActivity::class.java))
                finish()
            } else {
                progresso.visibility = android.view.View.GONE
            }
        }, 1000) // Pequeno delay para dar tempo de mostrar visualmente
    }

    private fun temTodasAsPermissoes(): Boolean {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED &&
                (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
                Settings.System.canWrite(this) &&
                (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || manager.isNotificationPolicyAccessGranted)
    }

}
