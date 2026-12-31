package fr.cap.app

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Fait sonner et vibrer comme un réveil, tant qu'il reste une tâche importante sans réponse (une minute au plus). */
class AlarmService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var player: MediaPlayer? = null
    private var timeout: Job? = null
    private val vibrator by lazy { getSystemService(VibratorManager::class.java).defaultVibrator }

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        // Android exige une notification avant tout arrêt, même si la file vient d'être vidée.
        show(queue.value.firstOrNull() ?: Task(title = "Cap", day = 0, since = 0))
        scope.launch {
            queue.collect { tasks -> if (tasks.isEmpty()) stopSelf() else show(tasks.first()) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (queue.value.isEmpty()) {
            stopSelf()
            return START_NOT_STICKY
        }
        vibrate()
        play()
        timeout?.cancel()
        timeout = scope.launch {
            delay(RING_MS)
            stop(this@AlarmService)
        }
        return START_NOT_STICKY
    }

    private fun show(t: Task) {
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED else 0
        ServiceCompat.startForeground(this, Notifs.ALARM_ID, Notifs.alarm(this, t), type)
    }

    /** L'usage « alarme » fait vibrer même quand le téléphone est en silencieux. */
    private fun vibrate() = vibrator.vibrate(
        VibrationEffect.createWaveform(longArrayOf(0, 700, 400, 700, 900), 0),
        VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM),
    )

    private fun play() {
        if (player != null) return
        val normal = getSystemService(AudioManager::class.java).ringerMode == AudioManager.RINGER_MODE_NORMAL
        if (!normal && !cap.prefs.settings.value.loudWhenSilent) return
        val uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: return
        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            mp.setDataSource(this, uri)
            mp.isLooping = true
            mp.prepare()
            mp.start()
            player = mp
        } catch (e: Exception) {
            // Sonnerie illisible : la vibration et le plein écran restent.
            Log.w("Cap", "Sonnerie illisible", e)
            mp.release()
        }
    }

    override fun onDestroy() {
        vibrator.cancel()
        player?.release()
        player = null
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val RING_MS = 60_000L
        private val queue = MutableStateFlow<List<Task>>(emptyList())
        val ringing: StateFlow<List<Task>> = queue

        fun ring(context: Context, tasks: List<Task>) {
            queue.update { old -> old.filter { o -> tasks.none { it.id == o.id } } + tasks }
            try {
                ContextCompat.startForegroundService(context, Intent(context, AlarmService::class.java))
            } catch (e: IllegalStateException) {
                // Démarrage refusé par le système : on se rabat sur un rappel classique plutôt que de se taire.
                Log.w("Cap", "Alarme refusée", e)
                fallback(context, silent = false)
            }
        }

        /** Arrête la sonnerie sans répondre : une notification classique reste affichée. */
        fun stop(context: Context) = fallback(context, silent = true)

        private fun fallback(context: Context, silent: Boolean) {
            val left = queue.value.filter { it.id != ActionReceiver.TEST_ID }
            queue.value = emptyList()
            val now = System.currentTimeMillis().toLocal()
            val settings = context.cap.prefs.settings.value
            val planner = Planner(settings)
            if (left.isEmpty()) return
            val shown = Notifs.shownReminders(context) + left.map { it.id }
            left.forEach { Notifs.remind(context, it, planner.next(it, now), settings, silent) }
            Notifs.bundle(context, shown.size)
        }

        fun keepOnly(context: Context, ids: Set<Long>) =
            queue.update { l -> l.filter { it.id in ids || it.id == ActionReceiver.TEST_ID } }
    }
}
