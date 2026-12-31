package fr.cap.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import fr.cap.app.Goal
import fr.cap.app.GoalState
import fr.cap.app.Task
import fr.cap.app.cap1
import fr.cap.app.label
import fr.cap.app.subLabel
import fr.cap.app.progress
import fr.cap.app.toLocal
import fr.cap.app.weeksLabel
import java.time.LocalDate

interface TaskActions {
    fun toggle(t: Task)
    fun tomorrow(t: Task)
    fun flag(t: Task)
    fun keep(t: Task)
    fun delete(t: Task)
    fun edit(t: Task)
    fun mark(g: GoalState)
    fun unmark(g: GoalState)
    fun editGoal(g: Goal?)
}

@Composable
fun HomeScreen(tasks: List<Task>, goals: List<GoalState>, today: LocalDate, needsSetup: Boolean, actions: TaskActions, onAdd: () -> Unit, onSettings: () -> Unit, onHistory: () -> Unit, onSetup: () -> Unit, backupFailing: Boolean = false) {
    val open = tasks.filter { it.doneAt == null }
    val late = open.filter { it.date < today }
    val now = open.filter { it.date == today }
    val later = open.filter { it.date > today }
    val done = tasks.filter { it.doneAt != null && it.doneAt.toLocal().toLocalDate() == today }.sortedByDescending { it.doneAt }
    val count = late.size + now.size
    var expanded by rememberSaveable { mutableStateOf<Long?>(null) }
    var openGoal by rememberSaveable { mutableStateOf<Long?>(null) }

    Box(Modifier.fillMaxSize().background(Ground)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(today.formatLong(), style = text(15, 500, Ink))
                    Text(
                        when { count > 1 -> "$count choses à faire"; count == 1 -> "1 chose à faire"; done.isNotEmpty() -> "Tout est fait"; else -> "Rien à faire" },
                        style = text(23, 800, Ink), modifier = Modifier.semantics { heading() },
                    )
                }
                IconTap(Ic.Sliders, "Réglages", onSettings)
            }
            HorizontalDivider(color = Line)
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 12.dp, end = 20.dp, bottom = 112.dp)) {
                if (needsSetup) item(key = "setup") { Warning("Ton téléphone peut encore bloquer des rappels", "Régler ça", onSetup) }
                if (backupFailing) item(key = "sauvegarde") { Warning("La sauvegarde ne marche plus", "Voir", onSettings) }
                section("En retard", Red, late, today, expanded, { expanded = it }, actions)
                section("Aujourd’hui", Ink, now, today, expanded, { expanded = it }, actions)
                section("Plus tard", Ink, later, today, expanded, { expanded = it }, actions)
                if (tasks.isEmpty()) item(key = "vide") {
                    Text("Ajoute la première chose à ne pas oublier avec le bouton +.", style = text(15, 500, Muted), modifier = Modifier.padding(start = 12.dp, top = 24.dp))
                }
                item(key = "objectifs") {
                    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Objectifs", style = text(14, 700, Blue), modifier = Modifier.weight(1f).padding(start = 12.dp).semantics { heading() })
                        Text("Ajouter", style = text(14, 600, Blue), modifier = Modifier.clip(Corner).clickable(role = Role.Button) { actions.editGoal(null) }
                            .semantics { contentDescription = "Ajouter un objectif" }.padding(horizontal = 12.dp, vertical = 13.dp))
                    }
                    if (goals.isEmpty()) Text("Sport, lecture, être plus détendu : ce que tu veux garder en tête, sans date limite.", style = text(13, 500, Muted), modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp))
                }
                items(goals, key = { "g${it.goal.id}" }) { g ->
                    GoalRow(g, openGoal == g.goal.id, { openGoal = if (openGoal == g.goal.id) null else g.goal.id }, actions)
                }
                section("Fait", Muted, done, today, expanded, { expanded = it }, actions)
                if (tasks.any { it.doneAt != null }) item(key = "historique") {
                    Text("Voir l’historique", style = text(14, 600, Blue), modifier = Modifier.clip(Corner).clickable(role = Role.Button, onClick = onHistory).padding(horizontal = 12.dp, vertical = 14.dp))
                }
            }
        }
        Box(
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(20.dp).size(60.dp).clip(Corner).background(Blue)
                .clickable(role = Role.Button, onClick = onAdd).semantics { contentDescription = "Ajouter une chose à faire" },
            contentAlignment = Alignment.Center,
        ) { Glyph(Ic.Plus, Ground, 28.dp, 2.6f) }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.section(
    name: String, color: androidx.compose.ui.graphics.Color, list: List<Task>, today: LocalDate,
    expanded: Long?, expand: (Long?) -> Unit, actions: TaskActions,
) {
    if (list.isEmpty()) return
    item(key = name) {
        Text(name, style = text(14, 700, color), modifier = Modifier.padding(start = 12.dp, top = 16.dp, bottom = 4.dp).semantics { heading() })
    }
    items(list, key = { it.id }) { t ->
        TaskRow(t, today, expanded == t.id && t.doneAt == null, { expand(if (expanded == t.id) null else t.id) }, actions, Modifier.animateItem())
    }
}

@Composable
private fun TaskRow(t: Task, today: LocalDate, open: Boolean, onExpand: () -> Unit, actions: TaskActions, modifier: Modifier) {
    val done = t.doneAt != null
    val hot = !done && (t.important || t.date < today)
    Column(modifier) {
        Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(46.dp).clip(Corner).clickable(role = Role.Checkbox) { actions.toggle(t) }
                    .semantics { contentDescription = (if (done) "Remettre à faire : " else "Marquer comme fait : ") + t.title },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(22.dp).clip(RoundedCornerShape(4.dp)).background(if (done) Dim else Ground)
                        .border(2.dp, if (done) Dim else if (hot) Red else Blue, RoundedCornerShape(4.dp)),
                    contentAlignment = Alignment.Center,
                ) { if (done) Glyph(Ic.Check, Ground, 16.dp, 3f) }
            }
            Column(
                Modifier.weight(1f).heightIn(min = 46.dp).clip(Corner).clickable(enabled = !done, onClick = onExpand).padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(t.title, style = text(15, 500, if (done) Muted else Ink), textDecoration = if (done) TextDecoration.LineThrough else null)
                Text(if (done) "Fait à ${t.doneAt!!.toLocal().toLocalTime().label()}" else subLabel(t, today), style = text(13, 500, if (hot) Red else Muted))
            }
        }
        if (open && t.note.isNotEmpty()) Text(t.note, style = text(14, 500, Ink), modifier = Modifier.padding(start = 50.dp, end = 8.dp, bottom = 10.dp))
        if (open) Row(Modifier.padding(start = 50.dp, bottom = 10.dp, top = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CapButton("Demain") { actions.tomorrow(t) }
            CapButton(if (t.important) "Normal" else "Important", look = if (t.important) Look.Plain else Look.Danger) { actions.flag(t) }
            CapButton("Modifier") { actions.edit(t) }
        }
        if (!done && t.postponed >= 3) Column(Modifier.padding(start = 50.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Reportée ${t.postponed} fois. Tu la gardes ?", style = text(13, 600, Ink))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CapButton("Garder") { actions.keep(t) }
                CapButton("Supprimer", look = Look.Danger) { actions.delete(t) }
            }
        }
        HorizontalDivider(color = Hair)
    }
}

@Composable
private fun Warning(message: String, label: String, onClick: () -> Unit) = Column(
    Modifier.padding(start = 12.dp, top = 16.dp).fillMaxWidth().clip(Corner).background(Panel).border(1.dp, Red, Corner).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
) {
    Text(message, style = text(15, 700, Ink))
    CapButton(label, look = Look.Main, onClick = onClick)
}

@Composable
private fun GoalRow(g: GoalState, open: Boolean, onExpand: () -> Unit, actions: TaskActions) = Column {
    Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        if (!g.counted) Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(Blue))
        } else Box(
            Modifier.size(46.dp).clip(Corner).clickable(role = Role.Button) { actions.mark(g) }.semantics { contentDescription = (if (g.reached) "Annuler la dernière fois : " else "Noter une fois : ") + g.goal.title },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(22.dp).clip(RoundedCornerShape(4.dp)).background(if (g.reached) Dim else Ground).border(1.5.dp, if (g.reached) Dim else Line, RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center,
            ) { if (g.reached) Glyph(Ic.Check, Ground, 16.dp, 3f) else Glyph(Ic.Plus, Blue, 14.dp, 3f) }
        }
        Row(Modifier.weight(1f).heightIn(min = 46.dp).clip(Corner).clickable(onClick = onExpand).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                Text(g.goal.title, style = text(15, 500, Ink))
                Text(g.weeksLabel(), style = text(13, 500, Muted))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(g.goal.target) { i ->
                    Box(Modifier.size(9.dp).clip(RoundedCornerShape(2.dp)).background(if (i < g.count) Blue else Panel).border(1.dp, if (i < g.count) Blue else Dim, RoundedCornerShape(2.dp)))
                }
            }
            if (g.counted) Text(g.progress(), style = text(14, 700, if (g.reached) Blue else Ink), modifier = Modifier.padding(start = 8.dp))
        }
    }
    if (open) Row(Modifier.padding(start = 50.dp, bottom = 10.dp, top = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CapButton("Modifier") { actions.editGoal(g.goal) }
        if (g.counted && g.count > 0) CapButton("Retirer une fois") { actions.unmark(g) }
    }
    HorizontalDivider(color = Hair)
}

@Composable
fun IconTap(icon: Ic, label: String, onClick: () -> Unit) = Box(
    Modifier.size(48.dp).clip(Corner).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
    contentAlignment = Alignment.Center,
) { Glyph(icon, Ink, 24.dp) }

private val FULL = java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", java.util.Locale.FRENCH)
fun LocalDate.formatLong(): String = format(FULL).replace(" 1 ", " 1er ").cap1()
