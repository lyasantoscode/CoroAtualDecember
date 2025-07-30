import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothProfile
import com.application.myapplication.qlearning.MeetingManager

class HeadphoneReceiver(private val meetingManager: MeetingManager) : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        when (intent.action) {
            Intent.ACTION_HEADSET_PLUG -> {
                val state = intent.getIntExtra("state", -1)
                if (state == 1) {
                    // Fone de ouvido com fio conectado
                    handleHeadphoneConnected(audioManager)
                }
            }
            BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED -> {
                val state = intent.getIntExtra(BluetoothAdapter.EXTRA_CONNECTION_STATE, -1)
                if (state == BluetoothAdapter.STATE_CONNECTED) {
                    // Fone bluetooth conectado
                    handleHeadphoneConnected(audioManager)
                }
            }
        }
    }

    private fun handleHeadphoneConnected(audioManager: AudioManager) {
        if (MeetingManager.emReuniao) { // ⬅️ Acessa diretamente o companion object
            val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val newVolume = (maxVolume * 0.4).toInt() // 40% do volume máximo
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newVolume, 0)
        }
    }

}
