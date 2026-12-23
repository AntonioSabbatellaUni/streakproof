package io.github.antoniosabbatellauni.streakproof

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class Kind { BED, FOOD, RUN, PLANT, READ, OTHER }

@Serializable
data class Habit(
    val id: Int,
    val name: String,
    val kind: Kind,
    /** ISO weekdays, 1 = Monday. Never empty. */
    val days: Set<Int>,
    /** Reminder, in minutes after midnight. */
    val time: Int,
    val done: Set<LocalDate> = emptySet(),
    /** Shown instead of the icon, only for [Kind.OTHER]. */
    val emoji: String? = null,
    /** What the photo must show, only for [Kind.OTHER]. */
    val see: String = "",
    /** Details of the [done] days. Days marked before photos existed have none. */
    val proofs: Map<LocalDate, Proof> = emptyMap(),
) {
    fun proof(date: LocalDate) = proofs[date] ?: Proof()

    fun mark(date: LocalDate, proof: Proof) = copy(done = done + date, proofs = proofs + (date to proof))

    fun unmark(date: LocalDate) = copy(done = done - date, proofs = proofs - date)

    fun isDue(date: LocalDate) = date.dayOfWeek.isoDayNumber in days

    /** When to remind on [date], in minutes after midnight: every 15 minutes for an hour, then every hour until midnight. */
    fun reminders(date: LocalDate): List<Int> =
        if (!isDue(date) || date in done) emptyList()
        else (listOf(0, 15, 30, 45) + (60..24 * 60 step 60)).map { time + it }.filter { it < 24 * 60 }

    /** Due days done in a row, now and at best. Today still open does not break the streak. */
    fun streaks(today: LocalDate): Streaks {
        var day = done.minOrNull() ?: return Streaks(0, 0)
        var now = 0
        var best = 0
        while (day <= today) {
            if (day in done) now++ else if (isDue(day) && day != today) now = 0
            best = maxOf(best, now)
            day = day.plus(DatePeriod(days = 1))
        }
        return Streaks(now, best)
    }
}

/** [photo] is a file name. [verified] is false when the user marked the day by hand. */
@Serializable
data class Proof(val photo: String? = null, val verified: Boolean = false, val note: String = "")

data class Streaks(val now: Int, val best: Int)

val everyDay = (1..7).toSet()

/** Names come from the translations. */
val suggested = listOf(
    Habit(1, "", Kind.BED, everyDay, 8 * 60),
    Habit(2, "", Kind.FOOD, everyDay, 8 * 60 + 30),
    Habit(3, "", Kind.READ, everyDay, 21 * 60),
    Habit(4, "", Kind.RUN, setOf(1, 3, 5), 18 * 60),
    Habit(5, "", Kind.PLANT, setOf(7), 10 * 60),
)

fun formatTime(minutes: Int) = "${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')}"

private val json = Json { ignoreUnknownKeys = true }

fun decodeHabits(text: String): List<Habit> = json.decodeFromString(text)

private val photoName = Regex("[0-9]+[.]jpg")

fun isPhotoName(name: String) = photoName.matches(name)

/** Reads the habits of a backup, which may come from anywhere: a photo name must not point outside its folder. */
fun decodeBackup(text: String): List<Habit> {
    val habits = decodeHabits(text)
    require(habits.all { h -> h.days.isNotEmpty() && h.days.all { it in 1..7 } && h.time in 0 until 24 * 60 })
    require(habits.distinctBy { it.id }.size == habits.size)
    require(habits.all { h -> h.proofs.values.all { it.photo == null || isPhotoName(it.photo) } })
    return habits
}

fun encodeHabits(habits: List<Habit>): String = json.encodeToString(habits)
