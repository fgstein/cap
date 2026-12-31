package fr.cap.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.cap.app.BackupInfo
import fr.cap.app.NEVER
import fr.cap.app.Settings
import fr.cap.app.Task
import fr.cap.app.cap1
import fr.cap.app.label
import fr.cap.app.toLocal
import java.time.LocalDate

@Composable
private fun Page(title: String, onBack: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize().background(Ground)) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = if (onBack == null) 24.dp else 8.dp, top = 14.dp, bottom = 14.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconTap(Ic.Back, "Retour", onBack)
        Text(title, style = text(23, 800, Ink), modifier = Modifier.semantics { heading() })
    }
    HorizontalDivider(color = Line)
    content()
}

@Composable
fun SettingsScreen(s: Settings, onChange: (Settings) -> Unit, onSetup: () -> Unit, onTile: () -> Unit, backup: BackupInfo?, today: LocalDate, onBackup: (BackupAction) -> Unit, onBack: () -> Unit) = Page("Réglages", onBack) {
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(24.dp)) {
        Title("Me relancer toutes les")
        Choice("Dans la journée", s.everyDay, EVERY, ::every, 132) { onChange(s.copy(everyDay = it)) }
        Choice("À heure fixe", s.everyTimed, EVERY, ::every, 132) { onChange(s.copy(everyTimed = it)) }
        Choice("Important", s.everyImportant, EVERY, ::every, 132) { onChange(s.copy(everyImportant = it)) }
        Choice("Bilan du soir", s.eveningAt, listOf(NEVER) + (17..23), { if (it == NEVER) "Jamais" else "$it h" }, 132) { onChange(s.copy(eveningAt = it)) }
        Text("Le nombre de choses qui restent, et un bouton pour tout remettre à demain.", style = text(13, 500, Muted))
        Spacer(Modifier.height(24.dp))
        Title("Me laisser dormir")
        Range("Semaine", s.quietFrom, s.quietTo) { a, b -> onChange(s.copy(quietFrom = a, quietTo = b)) }
        Range("Vendredi et samedi", s.weekendFrom, s.weekendTo) { a, b -> onChange(s.copy(weekendFrom = a, weekendTo = b)) }
        Text("Un rappel que tu fixes toi-même à une heure précise sonne quand même.", style = text(13, 500, Muted), modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(24.dp))
        Title("Affichage et son")
        Toggle("Tout masquer hors de l’appli", s.hideAll) { onChange(s.copy(hideAll = it)) }
        Text("Notifs, alarme et widget n’affichent que le début des mots : « App… plo… ».", style = text(13, 500, Muted))
        Toggle("Compteur du jour en haut de l’écran", s.pinned) { onChange(s.copy(pinned = it)) }
        Toggle("Objectifs en haut de l’écran", s.pinnedGoals) { onChange(s.copy(pinnedGoals = it)) }
        Text("Notif verte, silencieuse. L’objectif affiché change toutes les heures.", style = text(13, 500, Muted))
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Bouton dans le volet", style = text(14, 500, Ink))
                Text("Le nombre de choses à faire, à côté du Wi-Fi.", style = text(13, 500, Muted))
            }
            CapButton("Ajouter", onClick = onTile)
        }
        Toggle("Alarme sonore même en silencieux", s.loudWhenSilent) { onChange(s.copy(loudWhenSilent = it)) }
        Text("Sans cette option, l’alarme vibre mais ne sonne pas en silencieux.", style = text(13, 500, Muted))
        Spacer(Modifier.height(24.dp))
        Title("Sauvegarde")
        when {
            backup == null -> Text("Choisis un fichier : Cap y copiera tout, chaque jour.", style = text(13, 500, Muted))
            backup.failing(today) -> Text("« ${backup.name} » ne marche plus. Dernière copie : ${LocalDate.ofEpochDay(backup.day).label(today)}. Choisis un autre fichier.", style = text(13, 600, Red))
            else -> Text("Chaque jour dans « ${backup.name} ». Dernière copie : ${LocalDate.ofEpochDay(backup.day).label(today)}.", style = text(13, 500, Muted))
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (backup != null) CapButton("Sauvegarder") { onBackup(BackupAction.Now) }
            CapButton(if (backup == null) "Choisir un fichier" else "Changer", look = if (backup == null) Look.Main else Look.Plain) { onBackup(BackupAction.Choose) }
            CapButton("Restaurer") { onBackup(BackupAction.Restore) }
        }
        Text("Tout y est écrit en clair, même ce qui est privé.", style = text(13, 500, Muted), modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(24.dp))
        Column(Modifier.fillMaxWidth().clip(Corner).background(Panel).border(1.dp, Line, Corner).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Fiabilité sur Samsung", style = text(16, 800, Ink))
            Text("Vérifie que ton téléphone laisse passer tous les rappels, et essaie l’alarme.", style = text(13, 500, Ink))
            CapButton("Vérifier", look = Look.Main, onClick = onSetup)
        }
    }
}

enum class BackupAction { Now, Choose, Restore }

private val EVERY = listOf(15, 30, 60, 120)
private fun every(m: Int) = when (m) { 60 -> "1 heure"; 120 -> "2 heures"; else -> "$m min" }

@Composable
private fun Title(t: String) = Text(t, style = text(17, 800, Ink), modifier = Modifier.padding(bottom = 4.dp).semantics { heading() })

@Composable
private fun Choice(label: String, value: Int, options: List<Int>, name: (Int) -> String, width: Int, onPick: (Int) -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = text(14, 500, Ink), modifier = Modifier.weight(1f))
        Select(label, value, options, name, width, onPick)
    }

@Composable
private fun Range(label: String, from: Int, to: Int, onPick: (Int, Int) -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
        val hours = (0..23).toList()
        Text(label, style = text(14, 500, Ink), modifier = Modifier.weight(1f))
        Select("$label, début", from, hours, { "$it h" }, 84) { onPick(it, to) }
        Text("à", style = text(14, 500, Ink), modifier = Modifier.padding(horizontal = 8.dp))
        Select("$label, fin", to, hours, { "$it h" }, 84) { onPick(from, it) }
    }

@Composable
private fun Select(label: String, value: Int, options: List<Int>, name: (Int) -> String, width: Int, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.width(width.dp).height(44.dp).clip(Corner).background(Panel).border(1.dp, Line, Corner)
                .clickable(role = Role.DropdownList) { open = true }.semantics { contentDescription = "$label : ${name(value)}" }.padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(name(value), style = text(14, 500, Ink), modifier = Modifier.weight(1f))
            Glyph(Ic.Down, Muted, 18.dp)
        }
        DropdownMenu(open, { open = false }, containerColor = Panel) {
            options.forEach { o ->
                DropdownMenuItem({ Text(name(o), style = text(15, if (o == value) 700 else 500, if (o == value) Blue else Ink)) }, { onPick(o); open = false })
            }
        }
    }
}

@Composable
private fun Toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(Corner).clickable(role = Role.Switch) { onChange(!on) }, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = text(14, 500, Ink), modifier = Modifier.weight(1f).padding(end = 12.dp))
        CapSwitch(on)
    }

class Check(val title: String, val why: String, val ok: Boolean, val fix: () -> Unit)

@Composable
fun SetupScreen(checks: List<Check>, first: Boolean, onTest: () -> Unit, onDone: () -> Unit) = Page(if (first) "Bienvenue dans Cap" else "Rappels fiables", if (first) null else onDone) {
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Pour que rien ne se perde, ton téléphone doit laisser Cap te déranger.", style = text(15, 500, Ink))
        checks.forEach { c ->
            Row(Modifier.fillMaxWidth().clip(Corner).background(Panel).border(1.dp, if (c.ok) Line else Red, Corner).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(c.title, style = text(15, 700, Ink))
                    Text(c.why, style = text(13, 500, Muted))
                }
                if (c.ok) Glyph(Ic.Check, Blue, 24.dp, 2.6f, Modifier.semantics { contentDescription = "Autorisé" })
                else CapButton("Autoriser", look = Look.Main, onClick = c.fix)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text("Essaie l’alarme : appuie, verrouille le téléphone, et attends dix secondes.", style = text(14, 500, Ink))
        CapButton("Essayer l’alarme", Modifier.fillMaxWidth(), size = 15, onClick = onTest)
        CapButton(if (first) "Commencer" else "Terminé", Modifier.fillMaxWidth().height(52.dp), Look.Main, 16, onClick = onDone)
    }
}

@Composable
fun HistoryScreen(tasks: List<Task>, today: LocalDate, onUndo: (Task) -> Unit, onBack: () -> Unit) = Page("Historique", onBack) {
    val days = tasks.filter { it.doneAt != null }.sortedByDescending { it.doneAt }.groupBy { it.doneAt!!.toLocal().toLocalDate() }
    LazyColumn(contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp), modifier = Modifier.navigationBarsPadding()) {
        days.forEach { (day, list) ->
            item(key = day.toEpochDay()) { Text(day.label(today).cap1(), style = text(14, 700, Muted), modifier = Modifier.padding(top = 16.dp, bottom = 4.dp).semantics { heading() }) }
            items(list, key = { "t${it.id}" }) { t ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(t.title, style = text(15, 500, Ink))
                        Text("Fait à ${t.doneAt!!.toLocal().toLocalTime().label()}", style = text(13, 500, Muted))
                    }
                    CapButton("Remettre") { onUndo(t) }
                }
                HorizontalDivider(color = Hair)
            }
        }
    }
}

@Composable
fun AlarmScreen(title: String, time: String, footer: String, onDone: () -> Unit, onSnooze: () -> Unit, onTomorrow: () -> Unit) = Column(
    Modifier.fillMaxSize().background(Ground).statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.SpaceBetween,
) {
    Text(time, style = text(56, 600, Ink))
    Column(
        Modifier.fillMaxWidth().border(1.dp, Line, androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).padding(9.dp)
            .clip(Corner).background(RedPanel).border(2.dp, Red, Corner).padding(horizontal = 12.dp, vertical = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Glyph(Ic.Bell, Red, 56.dp, 1.6f)
        Text(title, style = text(27, 800, Ink), textAlign = TextAlign.Center, maxLines = 5)
        Text("Important", style = text(16, 600, Red))
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CapButton("Fait", Modifier.fillMaxWidth().height(72.dp), Look.Alarm, 19, onClick = onDone)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CapButton("+1 h", Modifier.weight(1f).height(58.dp), size = 16, onClick = onSnooze)
            CapButton("Demain", Modifier.weight(1f).height(58.dp), size = 16, onClick = onTomorrow)
        }
        Text(footer, style = text(14, 500, Ink))
    }
}
