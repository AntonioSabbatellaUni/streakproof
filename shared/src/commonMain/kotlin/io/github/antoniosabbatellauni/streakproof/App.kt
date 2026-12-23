@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.github.antoniosabbatellauni.streakproof

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.antoniosabbatellauni.streakproof.generated.*
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

private const val MAX_FIRST_HABITS = 3
private const val GRID_WEEKS = 16

private val Kind.icon: ImageVector
    get() = when (this) {
        Kind.BED -> Icons.Bed
        Kind.FOOD -> Icons.Food
        Kind.RUN -> Icons.Run
        Kind.PLANT -> Icons.Plant
        Kind.READ -> Icons.Book
        Kind.OTHER -> Icons.Edit
    }

private val Kind.suggestedName: StringResource?
    get() = when (this) {
        Kind.BED -> Res.string.habit_bed
        Kind.FOOD -> Res.string.habit_food
        Kind.RUN -> Res.string.habit_run
        Kind.PLANT -> Res.string.habit_plant
        Kind.READ -> Res.string.habit_read
        Kind.OTHER -> null
    }

/** The suggested habits, named in the language of the phone. */
@Composable
private fun suggestedHabits() = suggested.map { h -> h.copy(name = h.kind.suggestedName?.let { stringResource(it) }.orEmpty()) }

/** [habits] is null until the first ones are chosen. */
@Composable
fun App(
    phone: Phone,
    colors: ColorScheme,
    today: LocalDate,
    habits: List<Habit>?,
    onChange: (List<Habit>) -> Unit,
    /** Habit whose camera a reminder asks to open. */
    asked: Int?,
    onAsked: () -> Unit,
) {
    MaterialExpressiveTheme(colorScheme = colors) {
        Surface(Modifier.fillMaxSize()) {
            var editing by remember { mutableStateOf<Habit?>(null) }
            var viewing by remember { mutableStateOf<Int?>(null) }
            var proving by remember { mutableStateOf<Int?>(null) }
            LaunchedEffect(asked) {
                if (asked != null) {
                    if (habits?.find { it.id == asked }?.let { today in it.done } == false) proving = asked
                    onAsked()
                }
            }
            val open = editing
            val proved = habits?.find { it.id == proving }
            fun replace(new: List<Habit>) = onChange(habits.orEmpty().map { h -> new.find { it.id == h.id } ?: h })
            val viewed = habits?.find { it.id == viewing }
            when {
                habits == null -> FirstHabits(phone, onChange)
                proved != null -> key(proved.id) { // a reminder may switch habit while a photo is open
                    ProofScreen(phone, proved, today, onClose = { proving = null }) { day, proof ->
                        replace(listOf(proved.mark(day, proof)))
                    }
                }
                open != null -> {
                    phone.OnBack { editing = null }
                    val isNew = habits.none { it.id == open.id }
                    EditHabit(
                        open,
                        isNew,
                        phone,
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
                viewed != null -> {
                    phone.OnBack { viewing = null }
                    Detail(phone, viewed, today, ::replace, onEdit = { editing = viewed }, onClose = { viewing = null })
                }
                else -> Today(
                    phone,
                    habits,
                    today,
                    onAdd = { editing = Habit((habits.maxOfOrNull { it.id } ?: 0) + 1, "", Kind.READ, everyDay, 21 * 60) },
                    onOpen = { viewing = it.id },
                    onProof = { proving = it.id },
                    onChange = ::replace,
                    onRestored = onChange,
                    onReset = { onChange(habits.map { it.unmark(today) }) },
                )
            }
        }
    }
}

@Composable
private fun FirstHabits(phone: Phone, onStart: (List<Habit>) -> Unit) {
    val backup = phone.backup(onStart)
    val suggested = suggestedHabits()
    var chosen by remember { mutableStateOf(emptySet<Int>()) }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(24.dp))
            Title(stringResource(Res.string.first_title))
            Text(
                stringResource(Res.string.first_hint),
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
                    Badge(h, 48.dp, active = on)
                    Column(Modifier.weight(1f)) {
                        Text(h.name, style = MaterialTheme.typography.titleMedium, color = text)
                        Text(schedule(h), style = MaterialTheme.typography.bodyMedium, color = text)
                    }
                    if (on) Icon(Icons.Check, null, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
        BigButton(stringResource(Res.string.start_with, chosen.size), enabled = chosen.isNotEmpty()) {
            onStart(suggested.filter { it.id in chosen })
        }
        TextButton({ backup.restore() }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(Res.string.import_backup)) }
    }
}

@Composable
private fun Today(
    phone: Phone,
    habits: List<Habit>,
    today: LocalDate,
    onAdd: () -> Unit,
    onOpen: (Habit) -> Unit,
    onProof: (Habit) -> Unit,
    onChange: (List<Habit>) -> Unit,
    onRestored: (List<Habit>) -> Unit,
    onReset: () -> Unit,
) {
    val backup = phone.backup(onRestored)
    var confirmImport by remember { mutableStateOf(false) }
    var showAgent by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    val due = habits.filter { it.isDue(today) }.sortedBy { it.time }
    val (done, open) = due.partition { today in it.done }
    val rest = habits - due.toSet()
    val pager = rememberPagerState { open.size }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(scroll).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // Hidden on purpose: a long press on the title is a testing aid.
            Title(
                stringResource(Res.string.today),
                Modifier.weight(1f).combinedClickable(
                    interactionSource = null,
                    indication = null,
                    onLongClickLabel = stringResource(Res.string.reset_today),
                    onLongClick = { confirmReset = true },
                    onClick = {},
                ),
            )
            if (due.isNotEmpty()) Text(stringResource(Res.string.progress, done.size, due.size), style = MaterialTheme.typography.titleMedium)
            FilledTonalIconButton(onAdd, Modifier.size(48.dp)) { Icon(Icons.Add, stringResource(Res.string.new_habit)) }
        }
        if (due.isNotEmpty()) {
            LinearWavyProgressIndicator({ done.size.toFloat() / due.size }, Modifier.fillMaxWidth().padding(vertical = 12.dp))
        }
        if (habits.isNotEmpty() && phone.model != Model.Ready) {
            ModelCard(phone)
            Spacer(Modifier.height(12.dp))
        }
        if (habits.isNotEmpty()) phone.reminderProblem?.let { ReminderCard(phone, it) }
        if (open.isNotEmpty()) {
            HorizontalPager(
                pager,
                pageSpacing = 8.dp,
                verticalAlignment = Alignment.Top,
                key = { open[it].id },
            ) { page ->
                val h = open[page]
                Hero(Modifier.clickable(onClickLabel = stringResource(Res.string.open)) { onOpen(h) }) {
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                        Badge(h, 72.dp, active = true)
                        Column {
                            Text(h.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text(reminderText(h, today), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    BigButton(stringResource(Res.string.take_photo), icon = Icons.Camera) { onProof(h) }
                }
            }
            if (open.size > 1) Dots(open.size, pager.currentPage)
        } else {
            Hero {
                Badge(if (due.isEmpty()) Icons.Add else Icons.Celebration, 112.dp, active = true)
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(
                        if (habits.isEmpty()) Res.string.add_habit else if (due.isEmpty()) Res.string.rest_day else Res.string.all_done,
                    ),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        // Any order is fine: the time is only a reminder. A tap turns the big card to that habit.
        if (open.size > 1) {
            Section(
                stringResource(Res.string.still_open),
                open,
                today,
                onOpen = { h ->
                    scope.launch { scroll.animateScrollTo(0) }
                    scope.launch { pager.animateScrollToPage(open.indexOf(h)) }
                },
            ) { h ->
                FilledTonalIconButton({ onProof(h) }, Modifier.size(48.dp)) { Icon(Icons.Camera, stringResource(Res.string.take_photo)) }
            }
        }
        Section(stringResource(Res.string.done_section), done, today, onOpen) { Icon(Icons.Check, stringResource(Res.string.done), tint = MaterialTheme.colorScheme.primary) }
        Section(stringResource(Res.string.other_days), rest, today, onOpen) {}
        if (habits.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Grid(phone, habits, today, onChange) { day ->
                val done = habits.count { day in it.done }
                done.toFloat() / maxOf(done, habits.count { it.isDue(day) }, 1)
            }
        }
        TextButton({ showAgent = true }, Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Text(stringResource(if (phone.agent == null) Res.string.agent_connect else Res.string.agent_connected))
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
            TextButton({ backup.export(habits) }) { Text(stringResource(Res.string.export_backup)) }
            TextButton({ if (habits.isEmpty()) backup.restore() else confirmImport = true }) { Text(stringResource(Res.string.import_backup)) }
        }
    }
    if (showAgent) AgentDialog(phone) { showAgent = false }
    if (confirmImport) {
        AlertDialog(
            onDismissRequest = { confirmImport = false },
            confirmButton = {
                TextButton({
                    confirmImport = false
                    backup.restore()
                }) { Text(stringResource(Res.string.choose_file)) }
            },
            dismissButton = { TextButton({ confirmImport = false }) { Text(stringResource(Res.string.cancel)) } },
            title = { Text(stringResource(Res.string.import_title)) },
            text = { Text(stringResource(Res.string.import_text)) },
        )
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            confirmButton = { TextButton({ onReset(); confirmReset = false }) { Text(stringResource(Res.string.reset)) } },
            dismissButton = { TextButton({ confirmReset = false }) { Text(stringResource(Res.string.cancel)) } },
            title = { Text(stringResource(Res.string.reset_title)) },
            text = { Text(stringResource(Res.string.reset_text)) },
        )
    }
}

@Composable
private fun Detail(
    phone: Phone,
    habit: Habit,
    today: LocalDate,
    onChange: (List<Habit>) -> Unit,
    onEdit: () -> Unit,
    onClose: () -> Unit,
) {
    val streaks = habit.streaks(today)
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Title(habit.name, Modifier.weight(1f))
            FilledTonalIconButton(onEdit, Modifier.size(48.dp)) { Icon(Icons.Edit, stringResource(Res.string.edit)) }
            FilledTonalIconButton(onClose, Modifier.size(48.dp)) { Icon(Icons.Close, stringResource(Res.string.close)) }
        }
        Text(
            schedule(habit),
            Modifier.padding(top = 4.dp, bottom = 20.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat(streaks.now, stringResource(Res.string.in_a_row), MaterialTheme.colorScheme.primaryContainer, Modifier.weight(1.6f))
            Stat(streaks.best, stringResource(Res.string.best), MaterialTheme.colorScheme.surfaceContainerHigh, Modifier.weight(1f))
        }
        Spacer(Modifier.height(20.dp))
        Grid(phone, listOf(habit), today, onChange) { if (it in habit.done) 1f else 0f }
        val photos = habit.proofs.entries.filter { it.value.photo != null }.sortedByDescending { it.key }
        if (photos.isEmpty()) return@Column
        var opened by remember { mutableStateOf<LocalDate?>(null) }
        Text(
            stringResource(Res.string.photos),
            Modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp),
            style = MaterialTheme.typography.titleSmall,
        )
        // shortcut: the last 30 photos, use a lazy grid when people ask for older ones (the squares reach 16 weeks)
        for (row in photos.take(30).chunked(3)) {
            Row(Modifier.padding(bottom = 6.dp), Arrangement.spacedBy(6.dp)) {
                for ((day, proof) in row) {
                    Photo(
                        phone,
                        proof.photo!!,
                        400,
                        Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(18.dp))
                            .clickable(onClickLabel = phone.format(day)) { opened = day },
                    )
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        opened?.let { day -> Day(phone, day, listOf(habit), onChange) { opened = null } }
    }
}

@Composable
private fun Stat(value: Int, label: String, color: Color, modifier: Modifier) =
    Surface(modifier, RoundedCornerShape(28.dp), color) {
        Column(Modifier.padding(20.dp)) {
            Text("$value", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.ExtraBold)
            Text(label, style = MaterialTheme.typography.bodyLarge)
        }
    }

@Composable
private fun Day(phone: Phone, day: LocalDate, habits: List<Habit>, onChange: (List<Habit>) -> Unit, onClose: () -> Unit) =
    DayDialog(
        phone,
        day,
        habits.filter { day in it.done },
        onChange,
        onClose,
    )

@Composable
private fun Dots(count: Int, current: Int) =
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
        repeat(count) {
            val colors = MaterialTheme.colorScheme
            Box(
                Modifier.size(if (it == current) 20.dp else 8.dp, 8.dp)
                    .background(if (it == current) colors.primary else colors.outlineVariant, RoundedCornerShape(4.dp)),
            )
        }
    }

/** One column per week, Monday on top. [level] goes from 0 (nothing done) to 1. A done day opens its photos. */
@Composable
private fun Grid(phone: Phone, habits: List<Habit>, today: LocalDate, onChange: (List<Habit>) -> Unit, level: (LocalDate) -> Float) {
    var opened by remember { mutableStateOf<LocalDate?>(null) }
    val colors = MaterialTheme.colorScheme
    val start = today.minus(DatePeriod(days = today.dayOfWeek.isoDayNumber - 1 + 7 * (GRID_WEEKS - 1)))
    val weeks = List(GRID_WEEKS) { w -> List(7) { start.plus(DatePeriod(days = w * 7 + it)) } }
    val active = weeks.flatten().count { it <= today && level(it) > 0 }
    val label = stringResource(Res.string.active_days, active)
    Surface(shape = RoundedCornerShape(24.dp), color = colors.surfaceContainer) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(Res.string.last_weeks, GRID_WEEKS), style = MaterialTheme.typography.titleSmall)
            // Row by row: columns of cells drift apart when the cell width is rounded.
            Column(
                Modifier.padding(top = 12.dp).semantics { contentDescription = label },
                Arrangement.spacedBy(4.dp),
            ) {
                for (weekday in 0..6) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (week in weeks) {
                        val day = week[weekday]
                        val shape = RoundedCornerShape(5.dp)
                        val n = level(day)
                        Box(
                            Modifier.weight(1f).aspectRatio(1f).background(
                                if (day > today) Color.Transparent
                                else if (n > 0) colors.primary.copy(alpha = .3f + .7f * n)
                                else colors.surfaceContainerHighest,
                                shape,
                            ).then(if (day == today) Modifier.border(1.5.dp, colors.onSurface, shape) else Modifier)
                                .then(
                                    if (n > 0) Modifier.clickable(onClickLabel = phone.format(day)) { opened = day } else Modifier,
                                ),
                        )
                    }
                }
            }
        }
    }
    opened?.let { day -> Day(phone, day, habits, onChange) { opened = null } }
}

@Composable
private fun AgentDialog(phone: Phone, onClose: () -> Unit) = WideDialog(onClose) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.agent_connect), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            FilledTonalIconButton(onClose, Modifier.size(48.dp)) { Icon(Icons.Close, stringResource(Res.string.close)) }
        }
        val agent = phone.agent
        Text(stringResource(Res.string.agent_text))
        if (agent == null) {
            BigButton(stringResource(Res.string.agent_start)) { phone.startAgent() }
        } else if (agent.addresses.isEmpty()) {
            Text(stringResource(Res.string.agent_offline))
            BigButton(stringResource(Res.string.agent_stop)) { phone.stopAgent() }
        } else {
            val command = "claude mcp add --transport http streakproof ${agent.addresses.first()} --header \"Authorization: Bearer ${agent.key}\""
            Text(stringResource(Res.string.agent_run), style = MaterialTheme.typography.titleMedium)
            SelectionContainer {
                Text(
                    command,
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLowest, RoundedCornerShape(16.dp)).padding(16.dp),
                    fontFamily = FontFamily.Monospace,
                )
            }
            BigButton(stringResource(Res.string.agent_send)) { phone.send(command) }
            Text(stringResource(Res.string.agent_warning), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                TextButton({ phone.stopAgent() }) { Text(stringResource(Res.string.agent_stop)) }
                TextButton({ phone.resetAgentKey() }) { Text(stringResource(Res.string.agent_new_key)) }
            }
        }
    }
}

@Composable
private fun ReminderCard(phone: Phone, problem: ReminderProblem) =
    Surface(Modifier.fillMaxWidth().padding(bottom = 12.dp), RoundedCornerShape(24.dp), MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(12.dp)) {
            Text(stringResource(if (problem == ReminderProblem.LATE) Res.string.reminders_late else Res.string.reminders_blocked))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ phone.fixReminders() }) { Text(stringResource(Res.string.allow)) }
                TextButton({ phone.ignoreReminderProblem() }) { Text(stringResource(Res.string.not_now)) }
            }
        }
    }

@Composable
private fun Hero(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(36.dp), MaterialTheme.colorScheme.primaryContainer) {
        Column(modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }

@Composable
private fun Section(
    title: String,
    habits: List<Habit>,
    today: LocalDate,
    onOpen: (Habit) -> Unit,
    trailing: @Composable (Habit) -> Unit,
) {
    if (habits.isEmpty()) return
    Text(title, Modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall)
    Column(Modifier.clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(3.dp)) {
        for (h in habits) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable(onClickLabel = stringResource(Res.string.open)) { onOpen(h) }.padding(12.dp),
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                Badge(h, 48.dp, active = false)
                Column(Modifier.weight(1f)) {
                    Text(h.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (h.isDue(today)) reminderText(h, today) else schedule(h),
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
private fun EditHabit(
    habit: Habit,
    isNew: Boolean,
    phone: Phone,
    onClose: () -> Unit,
    onSave: (Habit) -> Unit,
    onDelete: () -> Unit,
) {
    val suggested = suggestedHabits()
    var pickEmoji by remember { mutableStateOf(false) }
    var h by remember { mutableStateOf(habit) }
    var pickTime by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Title(if (isNew) stringResource(Res.string.new_habit) else stringResource(Res.string.edit), Modifier.weight(1f))
                FilledTonalIconButton(onClose, Modifier.size(48.dp)) { Icon(Icons.Close, stringResource(Res.string.close)) }
            }
            Row(Modifier.padding(vertical = 16.dp), Arrangement.spacedBy(6.dp)) {
                for (s in suggested) {
                    Toggle(s.kind == h.kind, s.name, Modifier.weight(1f).height(56.dp), Role.RadioButton, {
                        // Keep a name the user typed, replace an empty or suggested one.
                        val keep = h.name.isNotBlank() && suggested.none { it.name == h.name }
                        h = h.copy(kind = s.kind, emoji = null, name = if (keep) h.name else s.name)
                    }) { Icon(s.kind.icon, null) }
                }
                Toggle(h.kind == Kind.OTHER, stringResource(Res.string.pick_emoji), Modifier.weight(1f).height(56.dp), Role.RadioButton, { pickEmoji = true }) {
                    h.emoji?.let { Text(it, fontSize = 24.sp) } ?: Icon(Icons.Edit, null)
                }
            }
            OutlinedTextField(
                h.name,
                { h = h.copy(name = it) },
                Modifier.fillMaxWidth(),
                label = { Text(stringResource(Res.string.name)) },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
            )
            if (h.kind == Kind.OTHER) {
                OutlinedTextField(
                    h.see,
                    { h = h.copy(see = it) },
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    label = { Text(stringResource(Res.string.what_to_see)) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                )
            }
            Text(stringResource(Res.string.when_), Modifier.padding(top = 24.dp, bottom = 8.dp), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for ((i, day) in dayNames().withIndex()) {
                    Toggle(i + 1 in h.days, day, Modifier.weight(1f).height(48.dp), Role.Checkbox, {
                        h = h.copy(days = if (i + 1 in h.days) h.days - (i + 1) else h.days + (i + 1))
                    }) { Text(day.take(1).uppercase()) }
                }
            }
            Row(
                Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .clickable(onClickLabel = stringResource(Res.string.change_time)) { pickTime = true }.padding(8.dp),
                Arrangement.SpaceBetween,
                Alignment.CenterVertically,
            ) {
                Text(formatTime(h.time), style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.ExtraBold)
                Icon(Icons.Edit, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!isNew) TextButton({ confirmDelete = true }) { Text(stringResource(Res.string.delete_habit), color = MaterialTheme.colorScheme.error) }
        }
        BigButton(stringResource(Res.string.save), enabled = h.name.isNotBlank() && h.days.isNotEmpty()) { onSave(h.copy(name = h.name.trim())) }
    }
    if (pickEmoji) {
        WideDialog({ pickEmoji = false }, Modifier.height(520.dp)) {
            Box(Modifier.padding(12.dp)) {
                phone.EmojiPicker { e ->
                    // A suggested name no longer fits a custom habit.
                    h = h.copy(kind = Kind.OTHER, emoji = e, name = if (suggested.any { it.name == h.name }) "" else h.name)
                    pickEmoji = false
                }
            }
        }
    }
    if (pickTime) {
        val state = rememberTimePickerState(h.time / 60, h.time % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            confirmButton = { TextButton({ h = h.copy(time = state.hour * 60 + state.minute); pickTime = false }) { Text("OK") } },
            dismissButton = { TextButton({ pickTime = false }) { Text(stringResource(Res.string.cancel)) } },
            text = { TimePicker(state) },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            confirmButton = { TextButton(onDelete) { Text(stringResource(Res.string.delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton({ confirmDelete = false }) { Text(stringResource(Res.string.cancel)) } },
            title = { Text(stringResource(Res.string.delete_title, habit.name)) },
            text = { Text(stringResource(Res.string.delete_text)) },
        )
    }
}

@Composable
private fun dayNames() = stringArrayResource(Res.array.days)

@Composable
private fun schedule(h: Habit): String {
    val names = dayNames()
    val days = if (h.days.size == 7) stringResource(Res.string.every_day) else h.days.sorted().joinToString(", ") { names[it - 1].take(3) }
    return stringResource(Res.string.schedule, days, formatTime(h.time)).replaceFirstChar { it.uppercase() }
}

@Composable
private fun reminderText(h: Habit, today: LocalDate): String {
    val streak = h.streaks(today).now
    return if (streak == 0) stringResource(Res.string.reminder, formatTime(h.time))
    else stringResource(Res.string.reminder_streak, formatTime(h.time), streak)
}

@Composable
fun Title(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold)

@Composable
fun BigButton(text: String, enabled: Boolean = true, icon: ImageVector? = null, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 64.dp), enabled) {
        if (icon != null) Icon(icon, null, Modifier.padding(end = 10.dp))
        Text(text, style = MaterialTheme.typography.titleMedium)
    }

@Composable
fun Badge(habit: Habit, size: Dp, active: Boolean) = Badge(habit.kind.icon, size, active, habit.emoji)

@Composable
private fun Badge(icon: ImageVector, size: Dp, active: Boolean, emoji: String? = null) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(size).background(
            if (active) colors.primary else colors.secondaryContainer,
            (if (active) MaterialShapes.Cookie9Sided else MaterialShapes.Cookie4Sided).toShape(),
        ),
        Alignment.Center,
    ) {
        if (emoji != null) Text(emoji, fontSize = (size.value * .42f).sp)
        else Icon(icon, null, Modifier.size(size / 2), if (active) colors.onPrimary else colors.onSecondaryContainer)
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
