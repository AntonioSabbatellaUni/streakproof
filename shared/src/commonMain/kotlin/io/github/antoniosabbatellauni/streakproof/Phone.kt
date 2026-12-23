package io.github.antoniosabbatellauni.streakproof

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.datetime.LocalDate

/** What the shared screens need from the phone they run on. Photos are named files private to the app. */
interface Phone {
    /** State of the vision model. Backed by Compose state. */
    val model: Model

    /** Waits for an unmetered network unless [metered]. Replaces a download already waiting. */
    fun downloadModel(metered: Boolean = false)

    /** Loads the model ahead of the first [check], which is slow otherwise. */
    suspend fun warmUp()

    /** Whether [photo] shows [habit], or null when the check itself failed. */
    suspend fun check(photo: String, habit: Habit): Boolean?

    /** What still keeps reminders from arriving, or from arriving on time. Backed by Compose state. */
    val reminderProblem: ReminderProblem?

    fun fixReminders()

    fun ignoreReminderProblem()

    suspend fun photo(name: String, maxSize: Int): ImageBitmap?

    fun format(date: LocalDate): String

    @Composable
    fun camera(modifier: Modifier): Camera

    /** How an agent reaches the app, or null while the access is off. Backed by Compose state. */
    val agent: AgentAccess?

    fun startAgent()

    fun stopAgent()

    /** Turns the access off and makes the old key useless. */
    fun resetAgentKey()

    /** Opens the share sheet. */
    fun send(text: String)

    /** Saves to and reads from a file the user picks. */
    @Composable
    fun backup(onRestored: (List<Habit>) -> Unit): Backup

    @Composable
    fun OnBack(action: () -> Unit)

    @Composable
    fun EmojiPicker(onPick: (String) -> Unit)
}

interface Camera {
    val ready: Boolean

    /** Takes a photo and returns its name, or null when it failed. */
    suspend fun shoot(): String?

    /** Does nothing on a phone with one camera. */
    fun flip()
}

enum class ReminderProblem { NOT_ALLOWED, LATE }

data class AgentAccess(val addresses: List<String>, val key: String)

interface Backup {
    fun export(habits: List<Habit>)
    fun restore()
}

sealed interface Model {
    data object Missing : Model
    /** [waiting]: the only network there is counts as metered, so nothing moves. */
    data class Downloading(val progress: Float, val waiting: Boolean = false) : Model
    data object Failed : Model
    data object Ready : Model
}
