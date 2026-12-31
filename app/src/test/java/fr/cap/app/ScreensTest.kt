package fr.cap.app

import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import fr.cap.app.ui.AlarmScreen
import fr.cap.app.ui.CapTheme
import fr.cap.app.ui.Check
import fr.cap.app.ui.EditForm
import fr.cap.app.ui.GoalForm
import fr.cap.app.ui.HistoryScreen
import fr.cap.app.ui.HomeScreen
import fr.cap.app.ui.SettingsScreen
import fr.cap.app.ui.SetupScreen
import fr.cap.app.ui.TaskActions
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Rendus des écrans à la taille du S23 (360 x 780) et parcours principaux. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "fr-w360dp-h780dp-xxhdpi")
class ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val today = LocalDate.of(2026, 12, 30)
    private val e = today.toEpochDay()
    private val doneAt = today.atTime(10, 12).toMillis()
    private val tasks = listOf(
        Task(1, "Appeler le plombier", e - 1, since = 0),
        Task(2, "Renouveler l’assurance auto", e, important = true, since = 0),
        Task(3, "Dentiste", e, 14 * 60, since = 0),
        Task(4, "Acheter des piles", e, since = 0),
        Task(5, "Faire les courses", e + 4, since = 0, repeat = Repeat.Week, repeatDays = 64),
        Task(6, "Appeler Mamie", e + 2, 18 * 60 + 30, since = 0),
        Task(7, "Envoyer le colis", e, doneAt = doneAt, since = 0),
    )
    private val goals = listOf(
        GoalState(Goal(1, "Sport", 1, 3), 1, 12, true),
        GoalState(Goal(2, "Lire", 3), 1, 4, false),
        GoalState(Goal(3, "Bien dormir", 5), 0, 0, false),
        GoalState(Goal(4, "Être plus détendu", 0), 0, 0, false),
    )
    private val log = mutableListOf<String>()
    private val actions = object : TaskActions {
        override fun toggle(t: Task) { log += "toggle ${t.id}" }
        override fun tomorrow(t: Task) { log += "tomorrow ${t.id}" }
        override fun flag(t: Task) { log += "flag ${t.id}" }
        override fun keep(t: Task) { log += "keep ${t.id}" }
        override fun delete(t: Task) { log += "delete ${t.id}" }
        override fun edit(t: Task) { log += "edit ${t.id}" }
        override fun mark(g: GoalState) { log += "mark ${g.goal.id}" }
        override fun unmark(g: GoalState) { log += "unmark ${g.goal.id}" }
        override fun editGoal(g: Goal?) { log += "goal ${g?.id}" }
    }
    private fun show(c: @Composable () -> Unit) = rule.setContent { CapTheme { androidx.compose.material3.Surface(content = c) } }
    private fun shot(name: String) = rule.onRoot().captureRoboImage("build/ecrans/$name.png")

    @Test fun accueil() {
        show { HomeScreen(tasks, goals, today, false, actions, { log += "add" }, {}, {}, {}) }
        rule.onNodeWithText("4 choses à faire").assertExists()
        rule.onNodeWithText("Appeler le plombier").performClick()
        shot("accueil")
        rule.onAllNodesWithText("Demain")[0].performClick()
        rule.onNodeWithText("Important").performClick()
        rule.onNodeWithContentDescription("Marquer comme fait : Dentiste").performClick()
        rule.onNodeWithContentDescription("Ajouter une chose à faire").performClick()
        assertEquals(listOf("tomorrow 1", "flag 1", "toggle 3", "add"), log)
    }

    @Test fun accueil_vide() { show { HomeScreen(emptyList(), emptyList(), today, true, actions, {}, {}, {}, {}) }; shot("vide") }
    @Test fun accueil_reports() { show { HomeScreen(listOf(tasks[3].copy(postponed = 3)), emptyList(), today, false, actions, {}, {}, {}, {}) }; shot("reports") }

    @Test fun ajout() {
        var saved: Task? = null
        show { EditForm(null, today, { saved = it }, {}, focus = false) }
        rule.onNodeWithContentDescription("Chose à faire").performTextInput("Rendre les clés à Sam ")
        rule.onNodeWithContentDescription("Note").performTextInput("Sonner deux fois")
        rule.onNodeWithText("Demain").performClick()
        rule.onNodeWithText("Important").performClick()
        rule.onNodeWithText("Privé").performClick()
        shot("ajout")
        rule.onNodeWithText("Ajouter").performClick()
        assertEquals(Task(title = "Rendre les clés à Sam", day = e + 1, important = true, since = 0, secret = true, note = "Sonner deux fois"), saved)
    }

    @Test fun ajout_chaque_dimanche() {
        var saved: Task? = null
        show { EditForm(null, today, { saved = it }, {}, focus = false) }
        rule.onNodeWithContentDescription("Chose à faire").performTextInput("Faire les courses")
        rule.onNodeWithText("Semaine").performClick()
        rule.onNodeWithContentDescription("dimanche").performClick()
        // Mercredi, choisi par défaut car c'est aujourd'hui.
        rule.onNodeWithContentDescription("mercredi").performClick()
        shot("recurrence")
        rule.onNodeWithText("Ajouter").performClick()
        assertEquals(Task(title = "Faire les courses", day = e + 4, since = 0, repeat = Repeat.Week, repeatDays = 64), saved)
    }

    @Test fun objectif() {
        var saved: Goal? = null
        show { GoalForm(null, { saved = it }, {}, focus = false) }
        rule.onNodeWithContentDescription("Objectif").performTextInput("Lire")
        rule.onNodeWithContentDescription("3 fois par semaine").performClick()
        rule.onNodeWithContentDescription("jeudi").performClick()
        shot("objectif")
        rule.onNodeWithText("Ajouter").performClick()
        assertEquals(Goal(title = "Lire", target = 3, weekday = 4), saved)
    }

    @Test fun objectif_sans_compter() {
        var saved: Goal? = null
        show { GoalForm(null, { saved = it }, {}, focus = false) }
        rule.onNodeWithContentDescription("Objectif").performTextInput("Être plus détendu")
        rule.onNodeWithText("Compter les fois par semaine").performClick()
        shot("sans_compter")
        rule.onNodeWithText("Ajouter").performClick()
        assertEquals(Goal(title = "Être plus détendu", target = 0), saved)
    }

    @Test fun accueil_objectifs() {
        show { HomeScreen(tasks.take(2), goals, today, false, actions, {}, {}, {}, {}) }
        rule.onNodeWithText("Lire").performClick()
        shot("objectifs")
        rule.onNodeWithContentDescription("Noter une fois : Lire").performClick()
        rule.onNodeWithContentDescription("Annuler la dernière fois : Sport").assertExists()
        rule.onNodeWithText("Retirer une fois").performClick()
        rule.onNodeWithContentDescription("Ajouter un objectif").performClick()
        assertEquals(listOf("mark 2", "unmark 2", "goal null"), log)
    }

    @Test fun modifier() { show { EditForm(tasks[5], today, {}, {}) }; shot("modifier") }
    @Test fun reglages() { show { SettingsScreen(Settings(), {}, {}, {}, null, today, {}, {}) }; shot("reglages") }
    @Test fun reglages_sauvegarde() {
        show { SettingsScreen(Settings(), {}, {}, {}, BackupInfo("u", "cap-sauvegarde.json", e), today, { log += it.name }, {}) }
        rule.onNodeWithText("Restaurer").performScrollTo().performClick()
        shot("reglages_bas")
        assertEquals(listOf("Restore"), log)
    }
    @Test fun note_seulement_ouverte() {
        show { HomeScreen(listOf(tasks[1].copy(note = "06 12 34 56 78, demander Paul")), emptyList(), today, false, actions, {}, {}, {}, {}) }
        rule.onNodeWithText("06 12 34 56 78, demander Paul").assertDoesNotExist()
        rule.onNodeWithText(tasks[1].title).performClick()
        rule.onNodeWithText("06 12 34 56 78, demander Paul").assertExists()
        shot("note")
    }
    @Test fun historique() { show { HistoryScreen(tasks + tasks[3].copy(id = 9, doneAt = doneAt - 86_400_000), today, {}, {}) }; shot("historique") }
    @Test fun bienvenue() {
        show { SetupScreen(listOf(Check("Notifications", "Pour afficher les rappels et le compteur du jour.", true) {}, Check("Batterie sans restriction", "Pour que Samsung ne mette pas Cap en veille.", false) {}, Check("Plein écran", "Pour l’alarme des choses importantes.", true) {}), true, {}, {}) }
        shot("bienvenue")
    }
    @Test fun alarme() { show { AlarmScreen("Renouveler l’assurance auto", "9:00", "Sans réponse, l’alarme revient à 9:30", {}, {}, {}) }; shot("alarme") }

    /** Robolectric ne sait pas remplir les listes de widget : voir WidgetHostActivity pour le contenu. */
    @Test fun widget_cadre() {
        val a = rule.activity
        lateinit var box: FrameLayout
        a.runOnUiThread {
            box = FrameLayout(a)
            box.addView(CapWidget.build(a, tasks.take(4), tasks.takeLast(1), goals, today, Settings()).apply(a, box))
            a.setContentView(box, FrameLayout.LayoutParams(1040, 1000))
        }
        rule.waitForIdle()
        assertEquals("4 aujourd’hui", box.findViewById<TextView>(R.id.title).text.toString())
    }
}
