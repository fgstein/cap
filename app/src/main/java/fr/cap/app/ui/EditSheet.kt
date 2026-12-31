package fr.cap.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import fr.cap.app.Goal
import fr.cap.app.Repeat
import fr.cap.app.Task
import fr.cap.app.dayBit
import fr.cap.app.firstDate
import fr.cap.app.mask
import fr.cap.app.weekdayName
import fr.cap.app.label
import java.time.LocalDate
import java.time.LocalTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditSheet(task: Task?, today: LocalDate, onDismiss: () -> Unit, onSave: (Task) -> Unit, onDelete: (Task) -> Unit) = ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = Ground,
    dragHandle = null,
) { EditForm(task, today, onSave, onDelete) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditForm(task: Task?, today: LocalDate, onSave: (Task) -> Unit, onDelete: (Task) -> Unit, focus: Boolean = true) {
    var title by rememberSaveable { mutableStateOf(task?.title ?: "") }
    var note by rememberSaveable { mutableStateOf(task?.note ?: "") }
    var day by rememberSaveable { mutableStateOf(task?.day ?: today.toEpochDay()) }
    var minute by rememberSaveable { mutableStateOf(task?.minute) }
    var important by rememberSaveable { mutableStateOf(task?.important ?: false) }
    var secret by rememberSaveable { mutableStateOf(task?.secret ?: false) }
    var repeat by rememberSaveable { mutableStateOf(task?.repeat ?: Repeat.None) }
    var weekdays by rememberSaveable { mutableStateOf(if (task?.repeat == Repeat.Week) task.repeatDays else 0) }
    var pickDay by rememberSaveable { mutableStateOf(false) }
    var pickTime by rememberSaveable { mutableStateOf(false) }
    val requester = remember { FocusRequester() }
    val date = LocalDate.ofEpochDay(day)

    fun save() {
        if (title.isBlank()) return
        val base = task ?: Task(title = "", day = day, since = 0)
        val days = when (repeat) {
            Repeat.Week -> weekdays
            // Reporter ou modifier une occurrence ne change pas le jour du mois choisi au départ.
            Repeat.Month -> if (task?.repeat == Repeat.Month && task.day == day) task.repeatDays else date.dayOfMonth
            else -> 0
        }
        val sameRule = task != null && task.repeat == repeat && task.repeatDays == days
        // Chaque semaine : la date découle des jours choisis. Une occurrence en retard le reste.
        val due = if (repeat == Repeat.Week && !sameRule) firstDate(repeat, days, today).toEpochDay() else day
        // Choisir une nouvelle date remet le compteur de reports à zéro.
        onSave(base.copy(title = title.trim(), note = note.trim(), day = due, minute = minute, important = important, secret = secret, repeat = repeat, repeatDays = days, postponed = if (task?.day == due) task.postponed else 0))
    }

    Column(
        Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(if (task == null) "À ne pas oublier" else "Modifier", style = text(18, 800, Ink))
        TitleField(title, { title = it }, "Appeler, acheter, envoyer…", "Chose à faire", requester, ::save)
        NoteField(note) { note = it }
        if (repeat != Repeat.Week) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val tomorrow = today.plusDays(1)
            val other = date != today && date != tomorrow
            CapButton("Aujourd’hui", look = if (date == today) Look.Main else Look.Plain) { day = today.toEpochDay() }
            CapButton("Demain", look = if (date == tomorrow) Look.Main else Look.Plain) { day = tomorrow.toEpochDay() }
            CapButton(if (other) date.format(SHORT) else "Autre jour", look = if (other) Look.Main else Look.Plain) { pickDay = true }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Répéter", style = text(14, 500, Ink))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(Repeat.None to "Jamais", Repeat.Day to "Jour", Repeat.Week to "Semaine", Repeat.Month to "Mois").forEach { (r, label) ->
                    CapButton(label, look = if (repeat == r) Look.Main else Look.Plain) {
                        repeat = r
                        if (r == Repeat.Week && weekdays == 0) weekdays = dayBit(date.dayOfWeek.value)
                    }
                }
            }
            if (repeat == Repeat.Week) DayPicker({ weekdays and dayBit(it) != 0 }) {
                val next = weekdays xor dayBit(it)
                // Il faut toujours au moins un jour.
                if (next != 0) weekdays = next
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Heure, si besoin", style = text(14, 500, Ink), modifier = Modifier.weight(1f))
            if (minute != null) CapButton("Retirer") { minute = null }
            CapButton(minute?.let { LocalTime.of(it / 60, it % 60).label() } ?: "Aucune", look = if (minute != null) Look.Main else Look.Plain) { pickTime = true }
        }
        SwitchRow("Important", "Alarme plein écran avec vibration", important, Red) { important = it }
        SwitchRow("Privé", privateHint(title), secret) { secret = it }
        CapButton(if (task == null) "Ajouter" else "Enregistrer", Modifier.fillMaxWidth().height(52.dp), Look.Main, 16, title.isNotBlank()) { save() }
        if (task != null) CapButton("Supprimer", Modifier.fillMaxWidth(), Look.Danger, 14) { onDelete(task) }
    }

    if (focus && task == null) LaunchedEffect(Unit) { requester.requestFocus() }

    if (pickDay) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = maxOf(day, today.toEpochDay()) * DAY_MS,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis / DAY_MS >= today.toEpochDay()
                override fun isSelectableYear(year: Int) = year >= today.year
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickDay = false },
            confirmButton = { TextButton({ state.selectedDateMillis?.let { day = it / DAY_MS }; pickDay = false }) { Text("OK") } },
            dismissButton = { TextButton({ pickDay = false }) { Text("Annuler") } },
        ) { DatePicker(state) }
    }
    if (pickTime) {
        val start = minute ?: ((LocalTime.now().hour + 1) % 24 * 60)
        val state = rememberTimePickerState(start / 60, start % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            title = { Text("Heure", style = text(16, 700, Ink)) },
            confirmButton = { TextButton({ minute = state.hour * 60 + state.minute; pickTime = false }) { Text("OK") } },
            dismissButton = { TextButton({ pickTime = false }) { Text("Annuler") } },
            text = { TimePicker(state) },
        )
    }
}

private fun privateHint(title: String) = if (title.isBlank()) "Masqué dans les notifs et le widget" else "Hors de l’appli : « ${mask(title)} »"

@Composable
private fun SwitchRow(title: String, sub: String, on: Boolean, color: androidx.compose.ui.graphics.Color = Blue, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().clip(Corner).toggleable(on, role = Role.Switch, onValueChange = onChange),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f).padding(end = 12.dp)) {
        Text(title, style = text(15, 700, Ink))
        Text(sub, style = text(13, 500, Muted))
    }
    CapSwitch(on, color)
}

@Composable
private fun DayPicker(on: (Int) -> Boolean, onPick: (Int) -> Unit) = Cells((1..7).map { it to weekdayName(it).take(1).uppercase() }, { weekdayName(it) }, on, onPick)

/** Sept cases côte à côte : les jours de la semaine, ou un nombre de fois. */
@Composable
private fun Cells(cells: List<Pair<Int, String>>, describe: (Int) -> String, on: (Int) -> Boolean, onPick: (Int) -> Unit) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        cells.forEach { (value, label) ->
            val sel = on(value)
            Box(
                Modifier.weight(1f).height(44.dp).clip(Corner).background(if (sel) Blue else Panel).border(1.dp, if (sel) Blue else Line, Corner)
                    .selectable(sel, role = Role.Button) { onPick(value) }.semantics { contentDescription = describe(value) },
                contentAlignment = Alignment.Center,
            ) { Text(label, style = text(14, 700, if (sel) Ground else Ink)) }
        }
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalSheet(goal: Goal?, onDismiss: () -> Unit, onSave: (Goal) -> Unit, onDelete: (Goal) -> Unit) = ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = Ground,
    dragHandle = null,
) { GoalForm(goal, onSave, onDelete) }

@Composable
fun GoalForm(goal: Goal?, onSave: (Goal) -> Unit, onDelete: (Goal) -> Unit, focus: Boolean = true) {
    var title by rememberSaveable { mutableStateOf(goal?.title ?: "") }
    var target by rememberSaveable { mutableStateOf(goal?.target?.takeIf { it > 0 } ?: 1) }
    var counted by rememberSaveable { mutableStateOf(goal?.target != 0) }
    var weekday by rememberSaveable { mutableStateOf(goal?.weekday) }
    var secret by rememberSaveable { mutableStateOf(goal?.secret ?: false) }
    val requester = remember { FocusRequester() }
    fun save() {
        if (title.isBlank()) return
        val base = goal ?: Goal(title = "")
        onSave(base.copy(title = title.trim(), target = if (counted) target else 0, weekday = weekday, secret = secret, notifiedDay = if (goal?.weekday == weekday) goal?.notifiedDay else null))
    }
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(if (goal == null) "Nouvel objectif" else "Modifier l’objectif", style = text(18, 800, Ink))
        TitleField(title, { title = it }, "Sport, lire, être plus détendu…", "Objectif", requester, ::save)
        SwitchRow("Compter les fois par semaine", if (counted) "Combien de fois :" else "Juste à garder en tête, rien à noter", counted) { counted = it }
        if (counted) Cells((1..7).map { it to "$it" }, { "$it fois par semaine" }, { it == target }) { target = it }
        Column {
            Text("Me le rappeler un jour précis", style = text(14, 500, Ink))
            Text(weekday?.let { "Une seule notif, le ${weekdayName(it)} matin" } ?: "Facultatif. Sans jour, l’objectif tourne dans la notif verte et reste dans le widget.", style = text(13, 500, Muted))
        }
        DayPicker({ it == weekday }) { weekday = if (weekday == it) null else it }
        SwitchRow("Privé", privateHint(title), secret) { secret = it }
        CapButton(if (goal == null) "Ajouter" else "Enregistrer", Modifier.fillMaxWidth().height(52.dp), Look.Main, 16, title.isNotBlank()) { save() }
        if (goal != null) CapButton("Supprimer", Modifier.fillMaxWidth(), Look.Danger, 14) { onDelete(goal) }
    }
    if (focus && goal == null) LaunchedEffect(Unit) { requester.requestFocus() }
}

@Composable
private fun NoteField(value: String, onChange: (String) -> Unit) = BasicTextField(
    value, onChange, maxLines = 6, textStyle = text(14, 500, Ink), cursorBrush = SolidColor(Blue),
    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Note" },
    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
    decorationBox = { field ->
        Box(Modifier.heightIn(min = 44.dp).clip(Corner).background(Panel).border(1.dp, Line, Corner).padding(horizontal = 14.dp, vertical = 12.dp), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text("Note, si besoin", style = text(14, 500, Muted))
            field()
        }
    },
)

@Composable
private fun TitleField(value: String, onChange: (String) -> Unit, hint: String, label: String, requester: FocusRequester, onDone: () -> Unit) = BasicTextField(
    value, onChange, singleLine = true, textStyle = text(16, 600, Ink), cursorBrush = SolidColor(Blue),
    modifier = Modifier.fillMaxWidth().focusRequester(requester).semantics { contentDescription = label },
    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
    keyboardActions = KeyboardActions(onDone = { onDone() }),
    decorationBox = { field ->
        Box(Modifier.height(52.dp).clip(Corner).background(Panel).border(1.dp, Blue, Corner).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(hint, style = text(16, 500, Muted))
            field()
        }
    },
)

private val SHORT = java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.FRENCH)
private const val DAY_MS = 86_400_000L

@Composable
fun CapSwitch(on: Boolean, color: androidx.compose.ui.graphics.Color = Blue) = Switch(
    on, null,
    colors = SwitchDefaults.colors(checkedTrackColor = color, checkedThumbColor = Ground, checkedBorderColor = color,
        uncheckedTrackColor = Panel, uncheckedThumbColor = Muted, uncheckedBorderColor = Line),
)
