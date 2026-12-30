package fr.cap.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.cap.app.Task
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
    var day by rememberSaveable { mutableStateOf(task?.day ?: today.toEpochDay()) }
    var minute by rememberSaveable { mutableStateOf(task?.minute) }
    var important by rememberSaveable { mutableStateOf(task?.important ?: false) }
    var pickDay by rememberSaveable { mutableStateOf(false) }
    var pickTime by rememberSaveable { mutableStateOf(false) }
    val requester = remember { FocusRequester() }
    val date = LocalDate.ofEpochDay(day)

    fun save() {
        if (title.isBlank()) return
        val base = task ?: Task(title = "", day = day, since = 0)
        // Choisir une nouvelle date remet le compteur de reports à zéro.
        onSave(base.copy(title = title.trim(), day = day, minute = minute, important = important, postponed = if (task?.day == day) task.postponed else 0))
    }

    Column(
        Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(if (task == null) "À ne pas oublier" else "Modifier", style = text(18, 800, Ink))
        BasicTextField(
            title, { title = it }, singleLine = true, textStyle = text(16, 600, Ink), cursorBrush = SolidColor(Blue),
            modifier = Modifier.fillMaxWidth().focusRequester(requester).semantics { contentDescription = "Chose à faire" },
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }),
            decorationBox = { field ->
                Box(Modifier.height(52.dp).clip(Corner).background(Panel).border(1.dp, Blue, Corner).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                    if (title.isEmpty()) Text("Appeler, acheter, envoyer…", style = text(16, 500, Muted))
                    field()
                }
            },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val tomorrow = today.plusDays(1)
            val other = date != today && date != tomorrow
            CapButton("Aujourd’hui", look = if (date == today) Look.Main else Look.Plain) { day = today.toEpochDay() }
            CapButton("Demain", look = if (date == tomorrow) Look.Main else Look.Plain) { day = tomorrow.toEpochDay() }
            CapButton(if (other) date.format(SHORT) else "Autre jour", look = if (other) Look.Main else Look.Plain) { pickDay = true }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Heure, si besoin", style = text(14, 500, Ink), modifier = Modifier.weight(1f))
            if (minute != null) CapButton("Retirer") { minute = null }
            CapButton(minute?.let { LocalTime.of(it / 60, it % 60).label() } ?: "Aucune", look = if (minute != null) Look.Main else Look.Plain) { pickTime = true }
        }
        Row(
            Modifier.fillMaxWidth().clip(Corner).clickable(role = Role.Switch) { important = !important },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Important", style = text(15, 700, Ink))
                Text("Alarme plein écran avec vibration", style = text(13, 500, Muted), overflow = TextOverflow.Ellipsis)
            }
            CapSwitch(important, Red)
        }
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

private val SHORT = java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.FRENCH)
private const val DAY_MS = 86_400_000L

@Composable
fun CapSwitch(on: Boolean, color: androidx.compose.ui.graphics.Color = Blue) = Switch(
    on, null,
    colors = SwitchDefaults.colors(checkedTrackColor = color, checkedThumbColor = Ground, checkedBorderColor = color,
        uncheckedTrackColor = Panel, uncheckedThumbColor = Muted, uncheckedBorderColor = Line),
)
