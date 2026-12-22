@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.github.antoniosabbatellauni.streakproof

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate

// shortcut: Italian only, move the texts to resources before adding a second language

private const val MAX_FIRST_HABITS = 3

private val Kind.icon: ImageVector
    get() = when (this) {
        Kind.BED -> Icons.Bed
        Kind.FOOD -> Icons.Food
        Kind.RUN -> Icons.Run
        Kind.PLANT -> Icons.Plant
        Kind.READ -> Icons.Book
    }

/** [habits] is null until the first ones are chosen. [onBack] installs the system back handler. */
@Composable
fun App(
    colors: ColorScheme,
    today: LocalDate,
    habits: List<Habit>?,
    onChange: (List<Habit>) -> Unit,
    onBack: @Composable (() -> Unit) -> Unit,
) {
    MaterialExpressiveTheme(colorScheme = colors) {
        Surface(Modifier.fillMaxSize()) {
            var editing by remember { mutableStateOf<Habit?>(null) }
            val open = editing
            when {
                habits == null -> FirstHabits(onChange)
                open != null -> {
                    onBack { editing = null }
                    val isNew = habits.none { it.id == open.id }
                    EditHabit(
                        open,
                        isNew,
                        onClose = { editing = null },
                        onSave = { h ->
                            onChange(if (isNew) habits + h else habits.map { if (it.id == h.id) h else it })
                            editing = null
                        },
                        onDelete = {
                            onChange(habits.filter { it.id != open.id })
                            editing = null
                        },
                    )
                }
                else -> Today(
                    habits,
                    today,
                    onAdd = { editing = Habit((habits.maxOfOrNull { it.id } ?: 0) + 1, "", Kind.READ, everyDay, 21 * 60) },
                    onOpen = { editing = it },
                    onDone = { h -> onChange(habits.map { if (it.id == h.id) h.copy(done = h.done + today) else it }) },
                )
            }
        }
    }
}

@Composable
private fun FirstHabits(onStart: (List<Habit>) -> Unit) {
    var chosen by remember { mutableStateOf(emptySet<Int>()) }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(24.dp))
            Title("Con cosa\ninizi?")
            Text(
                "Scegline da una a tre. Poi puoi cambiarle.",
                Modifier.padding(top = 8.dp, bottom = 24.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            for (h in suggested) {
                val on = h.id in chosen
                val enabled = on || chosen.size < MAX_FIRST_HABITS
                Row(
                    Modifier.padding(bottom = 8.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(if (on) 32.dp else 20.dp))
                        .background(if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                        .toggleable(on, enabled, Role.Checkbox) { chosen = if (it) chosen + h.id else chosen - h.id }
                        .padding(14.dp),
                    Arrangement.spacedBy(14.dp),
                    Alignment.CenterVertically,
                ) {
                    val text = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else .38f)
                    Badge(h.kind.icon, 48.dp, active = on)
                    Column(Modifier.weight(1f)) {
                        Text(h.name, style = MaterialTheme.typography.titleMedium, color = text)
                        Text(schedule(h), style = MaterialTheme.typography.bodyMedium, color = text)
                    }
                    if (on) Icon(Icons.Check, null, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
        BigButton(if (chosen.size == 1) "Inizia con una" else "Inizia con ${chosen.size}", enabled = chosen.isNotEmpty()) {
            onStart(suggested.filter { it.id in chosen })
        }
    }
}

@Composable
private fun Today(
    habits: List<Habit>,
    today: LocalDate,
    onAdd: () -> Unit,
    onOpen: (Habit) -> Unit,
    onDone: (Habit) -> Unit,
) {
    val due = habits.filter { it.isDue(today) }.sortedBy { it.time }
    val (done, open) = due.partition { today in it.done }
    val rest = habits - due.toSet()
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Title("Oggi", Modifier.weight(1f))
            if (due.isNotEmpty()) Text("${done.size} di ${due.size}", style = MaterialTheme.typography.titleMedium)
            FilledTonalIconButton(onAdd, Modifier.size(48.dp)) { Icon(Icons.Add, "Nuova abitudine") }
        }
        if (due.isNotEmpty()) {
            LinearWavyProgressIndicator({ done.size.toFloat() / due.size }, Modifier.fillMaxWidth().padding(vertical = 12.dp))
        }
        val next = open.firstOrNull()
        Surface(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(36.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            if (next != null) {
                Column(Modifier.clickable(onClickLabel = "Modifica") { onOpen(next) }.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Badge(next.kind.icon, 72.dp, active = true)
                        Column {
                            Text(next.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text("${formatTime(next.time)}, ${streakText(next, today)}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    BigButton("Segna come fatta") { onDone(next) }
                }
            } else {
                Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Badge(if (due.isEmpty()) Icons.Add else Icons.Celebration, 112.dp, active = true)
                    Spacer(Modifier.height(16.dp))
                    Text(
                        if (habits.isEmpty()) "Aggiungi un'abitudine" else if (due.isEmpty()) "Oggi riposo" else "Tutto fatto",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Section(null, open.drop(1), today, onOpen) { h -> TextButton({ onDone(h) }) { Text("Fatta") } }
        Section("Fatte", done, today, onOpen) { Icon(Icons.Check, "Fatta", tint = MaterialTheme.colorScheme.primary) }
        Section("Altri giorni", rest, today, onOpen) {}
    }
}

@Composable
private fun Section(
    title: String?,
    habits: List<Habit>,
    today: LocalDate,
    onOpen: (Habit) -> Unit,
    trailing: @Composable (Habit) -> Unit,
) {
    if (habits.isEmpty()) return
    if (title == null) Spacer(Modifier.height(8.dp))
    else Text(title, Modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall)
    Column(Modifier.clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(3.dp)) {
        for (h in habits) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable(onClickLabel = "Modifica") { onOpen(h) }.padding(12.dp),
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                Badge(h.kind.icon, 48.dp, active = false)
                Column(Modifier.weight(1f)) {
                    Text(h.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (h.isDue(today)) "${formatTime(h.time)}, ${streakText(h, today)}" else schedule(h),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                trailing(h)
            }
        }
    }
}

@Composable
private fun EditHabit(habit: Habit, isNew: Boolean, onClose: () -> Unit, onSave: (Habit) -> Unit, onDelete: () -> Unit) {
    var h by remember { mutableStateOf(habit) }
    var pickTime by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            IconButton(onClose, Modifier.size(48.dp)) { Icon(Icons.Close, "Chiudi") }
            Title(if (isNew) "Nuova abitudine" else "Modifica")
            Row(Modifier.padding(vertical = 16.dp), Arrangement.spacedBy(8.dp)) {
                for (s in suggested) {
                    Toggle(s.kind == h.kind, s.name, Modifier.weight(1f).height(56.dp), Role.RadioButton, {
                        // Keep a name the user typed, replace an empty or suggested one.
                        val keep = h.name.isNotBlank() && suggested.none { it.name == h.name }
                        h = h.copy(kind = s.kind, name = if (keep) h.name else s.name)
                    }) { Icon(s.kind.icon, null) }
                }
            }
            OutlinedTextField(
                h.name,
                { h = h.copy(name = it) },
                Modifier.fillMaxWidth(),
                label = { Text("Nome") },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
            )
            Text("Quando", Modifier.padding(top = 24.dp, bottom = 8.dp), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for ((i, day) in dayNames.withIndex()) {
                    Toggle(i + 1 in h.days, day, Modifier.weight(1f).height(48.dp), Role.Checkbox, {
                        h = h.copy(days = if (i + 1 in h.days) h.days - (i + 1) else h.days + (i + 1))
                    }) { Text(day.take(1).uppercase()) }
                }
            }
            Row(
                Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .clickable(onClickLabel = "Cambia ora") { pickTime = true }.padding(8.dp),
                Arrangement.SpaceBetween,
                Alignment.CenterVertically,
            ) {
                Text(formatTime(h.time), style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.ExtraBold)
                Icon(Icons.Edit, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!isNew) TextButton({ confirmDelete = true }) { Text("Elimina abitudine", color = MaterialTheme.colorScheme.error) }
        }
        BigButton("Salva", enabled = h.name.isNotBlank() && h.days.isNotEmpty()) { onSave(h.copy(name = h.name.trim())) }
    }
    if (pickTime) {
        val state = rememberTimePickerState(h.time / 60, h.time % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            confirmButton = { TextButton({ h = h.copy(time = state.hour * 60 + state.minute); pickTime = false }) { Text("OK") } },
            dismissButton = { TextButton({ pickTime = false }) { Text("Annulla") } },
            text = { TimePicker(state) },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            confirmButton = { TextButton(onDelete) { Text("Elimina", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton({ confirmDelete = false }) { Text("Annulla") } },
            title = { Text("Eliminare ${habit.name}?") },
            text = { Text("Perdi anche i giorni già segnati.") },
        )
    }
}

private val dayNames = listOf("lunedì", "martedì", "mercoledì", "giovedì", "venerdì", "sabato", "domenica")

private fun schedule(h: Habit): String {
    val days = if (h.days.size == 7) "Ogni giorno" else h.days.sorted().joinToString(", ") { dayNames[it - 1].take(3) }
    return "$days alle ${formatTime(h.time)}".replaceFirstChar { it.uppercase() }
}

private fun streakText(h: Habit, today: LocalDate) = when (val n = h.streak(today)) {
    0 -> "si comincia oggi"
    1 -> "1 di fila"
    else -> "$n di fila"
}

@Composable
private fun Title(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold)

@Composable
private fun BigButton(text: String, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 64.dp), enabled) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }

@Composable
private fun Badge(icon: ImageVector, size: Dp, active: Boolean) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(size).background(
            if (active) colors.primary else colors.secondaryContainer,
            (if (active) MaterialShapes.Cookie9Sided else MaterialShapes.Cookie4Sided).toShape(),
        ),
        Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(size / 2), if (active) colors.onPrimary else colors.onSecondaryContainer)
    }
}

@Composable
private fun Toggle(
    on: Boolean,
    label: String,
    modifier: Modifier,
    role: Role,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier.clip(RoundedCornerShape(if (on) 28.dp else 14.dp))
            .toggleable(on, role = role) { onToggle() }
            .semantics { contentDescription = label },
        color = if (on) colors.primary else colors.surfaceContainerHigh,
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}
