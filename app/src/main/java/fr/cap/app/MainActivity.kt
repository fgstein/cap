package fr.cap.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS
import android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT
import android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
import android.provider.Settings.EXTRA_APP_PACKAGE
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.cap.app.ui.BackupAction
import fr.cap.app.ui.CapTheme
import fr.cap.app.ui.Ink
import fr.cap.app.ui.Check
import fr.cap.app.ui.EditSheet
import fr.cap.app.ui.GoalSheet
import fr.cap.app.ui.HistoryScreen
import fr.cap.app.ui.HomeScreen
import fr.cap.app.ui.SettingsScreen
import fr.cap.app.ui.SetupScreen
import fr.cap.app.ui.TaskActions
import fr.cap.app.ui.text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private var checks by mutableStateOf<List<Check>>(emptyList())
    private var today by mutableStateOf(LocalDate.now())
    /** null = panneau fermé, 0 = nouvelle tâche, sinon la tâche à modifier. */
    private var editing by mutableStateOf<Long?>(null)

    /** Même principe pour les objectifs. */
    private var editingGoal by mutableStateOf<Long?>(null)

    private var message by mutableStateOf<String?>(null)
    /** Sauvegarde lue, en attente de confirmation. */
    private var restoring by mutableStateOf<Backup.Content?>(null)

    private val chooseBackup = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) backup("Sauvegarde faite. Elle sera refaite chaque jour.", "Impossible d’écrire dans ce fichier") { Backup.choose(this, uri) }
    }
    private val openBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) cap.scope.launch(Dispatchers.Main) {
            restoring = Backup.load(this@MainActivity, uri)
            if (restoring == null) message = "Ce fichier n’est pas une sauvegarde de Cap"
        }
    }
    private fun backup(ok: String, failed: String, f: suspend () -> Boolean) { cap.scope.launch(Dispatchers.Main) { message = if (f()) ok else failed } }

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        // Après un refus, Android ne repose plus la question : on ouvre la page de réglage.
        if (!ok && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) openNotificationSettings()
        onAllowed()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        if (savedInstanceState == null) readIntent(intent) else if (savedInstanceState.containsKey(ADD)) editing = savedInstanceState.getLong(ADD)
        if (savedInstanceState?.containsKey(GOAL) == true) editingGoal = savedInstanceState.getLong(GOAL)
        refreshChecks()
        setContent { CapTheme { Content() } }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        editing?.let { outState.putLong(ADD, it) }
        editingGoal?.let { outState.putLong(GOAL, it) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readIntent(intent)
    }

    private fun readIntent(i: Intent) {
        // Rouverte depuis les applis récentes, l'ancienne demande d'ajout ne compte plus.
        if (i.getBooleanExtra(ADD, false) && i.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) editing = 0
    }

    override fun onResume() {
        super.onResume()
        today = LocalDate.now()
        onAllowed()
    }

    private fun onAllowed() {
        refreshChecks()
        act { it.refresh() }
    }

    private fun act(f: suspend (Reminders) -> Unit) { cap.scope.launch { f(cap.reminders) } }

    @androidx.compose.runtime.Composable
    private fun Content() {
        val tasks by remember { cap.db.tasks().watch() }.collectAsStateWithLifecycle(null)
        val goalList by remember { cap.db.goals().watch() }.collectAsStateWithLifecycle(null)
        val marks by remember { cap.db.goals().watchMarks() }.collectAsStateWithLifecycle(null)
        val settings by cap.prefs.settings.collectAsStateWithLifecycle()
        val backupInfo by cap.prefs.backup.collectAsStateWithLifecycle()
        var screen by rememberSaveable { mutableStateOf(if (cap.prefs.welcomed) HOME else WELCOME) }
        val snack = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()

        LaunchedEffect(message) { message?.let { snack.showSnackbar(it); message = null } }
        LaunchedEffect(Unit) { while (true) { delay(20_000); today = LocalDate.now() } }
        BackHandler(screen != HOME && screen != WELCOME) { screen = if (screen == SETUP) SETTINGS else HOME }

        fun remove(t: Task) {
            act { it.delete(t) }
            scope.launch {
                if (snack.showSnackbar("« ${t.title} » supprimée", "Annuler", duration = androidx.compose.material3.SnackbarDuration.Long) == SnackbarResult.ActionPerformed) act { it.restore(t) }
            }
        }

        fun removeGoal(g: Goal) {
            scope.launch {
                val old = cap.reminders.deleteGoal(g.id)
                if (snack.showSnackbar("« ${g.title} » supprimé", "Annuler", duration = androidx.compose.material3.SnackbarDuration.Long) == SnackbarResult.ActionPerformed) act { it.restoreGoal(g, old) }
            }
        }

        val list = tasks ?: return
        val goals = GoalState.of(goalList ?: return, marks ?: return, today)
        Box(Modifier.fillMaxSize()) {
            when (screen) {
                WELCOME -> SetupScreen(checks, true, { cap.reminders.testAlarm() }) { cap.prefs.welcomed = true; screen = HOME }
                SETUP -> SetupScreen(checks, false, { cap.reminders.testAlarm() }) { screen = HOME }
                SETTINGS -> SettingsScreen(settings, { cap.prefs.save(it); act { r -> r.refresh() } }, { screen = SETUP }, {
                    CapTile.offer(this@MainActivity) { scope.launch { snack.showSnackbar(it) } }
                }, backupInfo, today, { a ->
                    when (a) {
                        BackupAction.Now -> backup("Sauvegarde faite", "Échec de la sauvegarde") { Backup.now(this@MainActivity) }
                        BackupAction.Choose -> chooseBackup.launch("cap-sauvegarde.json")
                        // Certaines applis de fichiers ne reconnaissent pas le type JSON.
                        BackupAction.Restore -> openBackup.launch(arrayOf("*/*"))
                    }
                }) { screen = HOME }
                HISTORY -> HistoryScreen(list, today, { t -> act { it.undo(t.id) } }) { screen = HOME }
                else -> HomeScreen(
                    list, goals, today, checks.any { !it.ok },
                    object : TaskActions {
                        override fun toggle(t: Task) = act { it.toggle(t.id) }
                        override fun tomorrow(t: Task) = act { it.tomorrow(t.id) }
                        override fun flag(t: Task) = act { it.flag(t.id) }
                        override fun keep(t: Task) = act { it.keep(t.id) }
                        override fun delete(t: Task) = remove(t)
                        override fun edit(t: Task) { editing = t.id }
                        override fun mark(g: GoalState) {
                            // Même geste que dans le widget : appuyer sur une case cochée la décoche.
                            if (g.reached) return act { it.unmark(g.goal.id) }
                            act { it.mark(g.goal.id) }
                            scope.launch {
                                snack.currentSnackbarData?.dismiss()
                                if (snack.showSnackbar("${g.goal.title} : noté", "Annuler", duration = androidx.compose.material3.SnackbarDuration.Short) == SnackbarResult.ActionPerformed) act { it.unmark(g.goal.id) }
                            }
                        }
                        override fun unmark(g: GoalState) = act { it.unmark(g.goal.id) }
                        override fun editGoal(g: Goal?) { editingGoal = g?.id ?: 0 }
                    },
                    onAdd = { editing = 0 }, onSettings = { screen = SETTINGS }, onHistory = { screen = HISTORY }, onSetup = { screen = SETUP },
                    backupFailing = backupInfo?.failing(today) == true,
                )
            }
            SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 88.dp))
        }
        restoring?.let { c ->
            fun many(n: Int, name: String) = "$n $name" + if (n > 1) "s" else ""
            AlertDialog(
                onDismissRequest = { restoring = null },
                title = { Text("Restaurer cette sauvegarde ?", style = text(17, 800, Ink)) },
                text = {
                    Text("Elle date du ${LocalDate.ofEpochDay(c.day).label(LocalDate.EPOCH)} et contient ${many(c.tasks.count { it.doneAt == null }, "tâche")} à faire et ${many(c.goals.size, "objectif")}. Tout ce qui est dans Cap maintenant sera remplacé.", style = text(14, 500, Ink))
                },
                confirmButton = { TextButton({ restoring = null; act { it.restoreAll(c) }; message = "Sauvegarde restaurée" }) { Text("Remplacer") } },
                dismissButton = { TextButton({ restoring = null }) { Text("Annuler") } },
            )
        }
        editingGoal?.let { id ->
            val goal = goals.find { it.goal.id == id }?.goal
            if (id == 0L || goal != null) GoalSheet(
                goal, onDismiss = { editingGoal = null },
                onSave = { g -> act { it.saveGoal(g) }; editingGoal = null },
                onDelete = { g -> editingGoal = null; removeGoal(g) },
            )
        }
        editing?.let { id ->
            val task = list.find { it.id == id }
            if (id == 0L || task != null) EditSheet(
                task, today, onDismiss = { editing = null },
                onSave = { t -> act { it.save(t) }; editing = null },
                onDelete = { t -> editing = null; remove(t) },
            )
        }
    }

    // L'appli n'est pas destinée au Play Store, et ne servirait à rien si la batterie l'endormait.
    @SuppressLint("BatteryLife")
    private fun refreshChecks() {
        val nm = getSystemService(NotificationManager::class.java)
        checks = buildList {
            add(Check("Notifications", "Pour afficher les rappels et le compteur du jour.",
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED && nm.areNotificationsEnabled()) {
                if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) openNotificationSettings()
                else askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            })
            add(Check("Batterie sans restriction", "Pour que Samsung ne mette pas Cap en veille.",
                getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)) {
                startActivity(Intent(ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            })
            if (Build.VERSION.SDK_INT >= 34) add(Check("Plein écran", "Pour l’alarme des choses importantes.", nm.canUseFullScreenIntent()) {
                startActivity(Intent(ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName")))
            })
        }
    }

    private fun openNotificationSettings() = startActivity(Intent(ACTION_APP_NOTIFICATION_SETTINGS).putExtra(EXTRA_APP_PACKAGE, packageName))

    companion object {
        const val ADD = "add"
        private const val GOAL = "goal"
        private const val HOME = "home"
        private const val WELCOME = "welcome"
        private const val SETUP = "setup"
        private const val SETTINGS = "settings"
        private const val HISTORY = "history"
    }
}
