package fr.cap.app

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.cap.app.ui.AlarmScreen
import fr.cap.app.ui.CapTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalTime

/** Plein écran affiché par-dessus l'écran verrouillé. Se ferme quand plus rien ne sonne. */
class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            val ringing by AlarmService.ringing.collectAsStateWithLifecycle()
            var time by remember { mutableStateOf(LocalTime.now()) }
            LaunchedEffect(Unit) { while (true) { delay(1000); time = LocalTime.now() } }
            LaunchedEffect(ringing.isEmpty()) { if (ringing.isEmpty()) finish() }
            val t = ringing.firstOrNull()
            CapTheme {
                if (t != null) AlarmScreen(
                    t.shown(cap.prefs.settings.value), time.label(), footer(t),
                    onDone = { answer(t) { it.done(t.id) } },
                    onSnooze = { answer(t) { it.snooze(t.id) } },
                    onTomorrow = { answer(t) { it.tomorrow(t.id) } },
                )
            }
        }
    }

    private fun footer(t: Task): String {
        if (t.id == ActionReceiver.TEST_ID) return "Si tu lis ceci, l’alarme fonctionne"
        val next = Planner(cap.prefs.settings.value).next(t, System.currentTimeMillis().toLocal())
        return "Sans réponse, l’alarme revient ${nextLabel(next)}"
    }

    private fun answer(t: Task, f: suspend (Reminders) -> Unit) {
        if (t.id == ActionReceiver.TEST_ID) AlarmService.stop(this) else cap.scope.launch { f(cap.reminders) }
    }

    /** Les boutons de volume font taire l'alarme, comme pour un réveil. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            AlarmService.stop(this)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}
