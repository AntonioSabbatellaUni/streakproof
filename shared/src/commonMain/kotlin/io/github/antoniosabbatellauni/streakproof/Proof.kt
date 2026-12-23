@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.github.antoniosabbatellauni.streakproof

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.antoniosabbatellauni.streakproof.generated.*
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource

/** Camera, then the check. A recognised photo is saved at once, any other can be marked by hand. */
@Composable
fun ProofScreen(phone: Phone, habit: Habit, today: LocalDate, onClose: () -> Unit, onSave: (LocalDate, Proof) -> Unit) {
    val day = remember { today } // the photo counts for the day it was started, also after midnight
    var shot by remember { mutableStateOf<String?>(null) }
    var checked by remember { mutableStateOf(false) }
    var shows by remember { mutableStateOf<Boolean?>(null) }
    var note by remember { mutableStateOf("") }
    val photo = shot
    val recognised = checked && shows == true
    fun accept() {
        if (!recognised || note.isNotBlank()) onSave(day, Proof(photo, recognised, note.trim()))
        onClose()
    }

    phone.OnBack { if (recognised) accept() else onClose() }
    LaunchedEffect(phone.model) { if (phone.model == Model.Ready) phone.warmUp() }
    LaunchedEffect(photo, phone.model) {
        if (photo != null && !checked && phone.model == Model.Ready) {
            shows = phone.check(photo, habit)
            if (shows == true) onSave(day, Proof(photo, verified = true))
            checked = true
        }
    }
    if (photo == null) {
        Shoot(phone, habit, onClose) { shot = it }
        return
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Photo(phone, photo, 1024, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(44.dp)))
            Spacer(Modifier.height(20.dp))
            when {
                recognised -> {
                    val streak = habit.mark(day, Proof()).streaks(day).now
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("$streak", style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.ExtraBold)
                        Text(
                            stringResource(Res.string.in_a_row),
                            Modifier.padding(bottom = 10.dp),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                    OutlinedTextField(
                        note,
                        { note = it },
                        Modifier.fillMaxWidth().padding(top = 12.dp),
                        label = { Text(stringResource(Res.string.note)) },
                        shape = RoundedCornerShape(18.dp),
                    )
                }
                checked -> {
                    Title(stringResource(if (shows == null) Res.string.check_failed else Res.string.not_recognised))
                    Text(
                        stringResource(Res.string.frame, whatToSee(habit)),
                        Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                phone.model == Model.Ready -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LoadingIndicator()
                    Text(stringResource(Res.string.checking), style = MaterialTheme.typography.titleLarge)
                }
                else -> ModelCard(phone)
            }
        }
        if (recognised) {
            BigButton(stringResource(Res.string.finish)) { accept() }
        } else if (checked || phone.model != Model.Ready) {
            BigButton(stringResource(Res.string.retry)) {
                shot = null
                checked = false
            }
            TextButton({ accept() }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(Res.string.mark_anyway)) }
        }
    }
}

@Composable
private fun Shoot(phone: Phone, habit: Habit, onClose: () -> Unit, onShot: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(habit.name, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            FilledTonalIconButton(onClose, Modifier.size(48.dp)) { Icon(Icons.Close, stringResource(Res.string.close)) }
        }
        var camera: Camera? = null
        Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 16.dp).clip(RoundedCornerShape(36.dp)), Alignment.BottomCenter) {
            camera = phone.camera(Modifier.fillMaxSize())
            Text(
                stringResource(if (failed) Res.string.shot_failed else Res.string.frame, whatToSee(habit)),
                Modifier.padding(16.dp).background(Color.Black.copy(alpha = .7f), RoundedCornerShape(20.dp)).padding(16.dp, 10.dp),
                Color.White,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        val cam = camera
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
            Spacer(Modifier.size(56.dp))
            FilledIconButton(
                {
                    busy = true
                    scope.launch {
                        val name = cam?.shoot()
                        busy = false
                        failed = name == null
                        if (name != null) onShot(name)
                    }
                },
                Modifier.size(88.dp),
                enabled = cam?.ready == true && !busy,
                shape = MaterialShapes.Cookie12Sided.toShape(),
            ) { Icon(Icons.Camera, stringResource(Res.string.take_photo), Modifier.size(36.dp)) }
            FilledTonalIconButton({ cam?.flip() }, Modifier.size(56.dp), enabled = cam?.ready == true && !busy) {
                Icon(Icons.Flip, stringResource(Res.string.flip))
            }
        }
    }
}

/** Offers and follows the model download. Shows nothing once the model is there. */
@Composable
fun ModelCard(phone: Phone) {
    val model = phone.model
    if (model == Model.Ready) return
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(24.dp), MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(12.dp)) {
            Text(stringResource(Res.string.model_title), style = MaterialTheme.typography.titleMedium)
            if (model is Model.Downloading) {
                if (model.waiting) {
                    Text(stringResource(Res.string.model_waiting))
                    Button({ phone.downloadModel(metered = true) }) { Text(stringResource(Res.string.download_anyway)) }
                } else {
                    LinearWavyProgressIndicator({ model.progress }, Modifier.fillMaxWidth())
                    Text(stringResource(Res.string.model_progress, (model.progress * 100).toInt()))
                }
            } else {
                Text(stringResource(if (model == Model.Failed) Res.string.model_failed else Res.string.model_text))
                Button({ phone.downloadModel() }) { Text(stringResource(Res.string.download)) }
            }
        }
    }
}

/** Everything done on [day]: photo, habit and an optional note that can be edited. */
@Composable
fun DayDialog(phone: Phone, day: LocalDate, habits: List<Habit>, onChange: (List<Habit>) -> Unit, onClose: () -> Unit) {
    val notes = remember(day) { mutableStateMapOf<Int, String>() }
    fun close() {
        // All at once: a second change would start from the list before the first.
        val changed = habits.mapNotNull { h ->
            val note = notes[h.id]?.trim()
            if (note == null || note == h.proof(day).note) null else h.mark(day, h.proof(day).copy(note = note))
        }
        if (changed.isNotEmpty()) onChange(changed)
        onClose()
    }
    WideDialog({ close() }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(phone.format(day), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                FilledTonalIconButton({ close() }, Modifier.size(48.dp)) { Icon(Icons.Close, stringResource(Res.string.close)) }
            }
            for (h in habits) {
                val proof = h.proof(day)
                proof.photo?.let { Photo(phone, it, 1024, Modifier.fillMaxWidth().aspectRatio(4 / 3f).clip(RoundedCornerShape(20.dp))) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Badge(h, 48.dp, active = proof.verified)
                    Column {
                        Text(h.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(if (proof.verified) Res.string.verified else Res.string.by_hand),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                OutlinedTextField(
                    notes[h.id] ?: proof.note,
                    { notes[h.id] = it },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(Res.string.note)) },
                    shape = RoundedCornerShape(18.dp),
                )
            }
        }
    }
}

/** As wide as the cards of the page behind it. */
@Composable
fun WideDialog(onClose: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier.padding(16.dp).fillMaxWidth(),
            RoundedCornerShape(32.dp),
            MaterialTheme.colorScheme.surfaceContainerHigh,
            content = content,
        )
    }

@Composable
fun Photo(phone: Phone, name: String, maxSize: Int, modifier: Modifier) {
    val image by produceState<ImageBitmap?>(null, name) { value = phone.photo(name, maxSize) }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

@Composable
private fun whatToSee(habit: Habit) = when (habit.kind) {
    Kind.BED -> stringResource(Res.string.see_bed)
    Kind.FOOD -> stringResource(Res.string.see_food)
    Kind.RUN -> stringResource(Res.string.see_run)
    Kind.PLANT -> stringResource(Res.string.see_plant)
    Kind.READ -> stringResource(Res.string.see_read)
    Kind.OTHER -> habit.see.ifBlank { habit.name }
}
