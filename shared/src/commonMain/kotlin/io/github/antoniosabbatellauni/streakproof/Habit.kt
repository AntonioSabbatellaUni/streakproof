package io.github.antoniosabbatellauni.streakproof

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class Kind { BED, FOOD, RUN, PLANT, READ }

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
) {
    fun isDue(date: LocalDate) = date.dayOfWeek.isoDayNumber in days

    /** Due days done in a row. Today still open does not break the streak. */
    fun streak(today: LocalDate): Int {
        val first = done.minOrNull() ?: return 0
        var n = if (today in done) 1 else 0
        var day = today.minus(DatePeriod(days = 1))
        while (day >= first) {
            if (day in done) n++ else if (isDue(day)) break
            day = day.minus(DatePeriod(days = 1))
        }
        return n
    }
}

val everyDay = (1..7).toSet()

val suggested = listOf(
    Habit(1, "Rifare il letto", Kind.BED, everyDay, 8 * 60),
    Habit(2, "Colazione sana", Kind.FOOD, everyDay, 8 * 60 + 30),
    Habit(3, "Leggere 20 minuti", Kind.READ, everyDay, 21 * 60),
    Habit(4, "Correre", Kind.RUN, setOf(1, 3, 5), 18 * 60),
    Habit(5, "Innaffiare le piante", Kind.PLANT, setOf(7), 10 * 60),
)

fun formatTime(minutes: Int) = "${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')}"

private val json = Json { ignoreUnknownKeys = true }

fun decodeHabits(text: String): List<Habit> = json.decodeFromString(text)

fun encodeHabits(habits: List<Habit>): String = json.encodeToString(habits)
