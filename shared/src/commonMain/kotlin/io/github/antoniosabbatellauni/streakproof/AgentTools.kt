package io.github.antoniosabbatellauni.streakproof

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** [habits] is the new list, or null when nothing changed. */
class AgentAnswer(val text: String, val habits: List<Habit>? = null)

/**
 * What an agent may do. There is no tool to mark a day, delete a habit or see photos, on purpose:
 * a streak an agent can grow proves nothing. A wrong argument throws IllegalArgumentException with a text for the agent.
 */
class AgentTool(
    val name: String,
    val description: String,
    val properties: JsonObject,
    val required: List<String>,
    val run: (arguments: JsonObject, habits: List<Habit>, today: LocalDate) -> AgentAnswer,
)

private val weekdays = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")

private val id = buildJsonObject {
    putJsonObject("id") {
        put("type", "integer")
        put("description", "Habit id from list_habits")
    }
}

private val details = buildJsonObject {
    fun text(name: String, description: String) = putJsonObject(name) {
        put("type", "string")
        put("description", description)
    }
    text("name", "Name shown in the app")
    putJsonObject("days") {
        put("type", "array")
        put("description", "Weekdays the habit is due")
        putJsonObject("items") {
            put("type", "string")
            putJsonArray("enum") { weekdays.forEach { add(it) } }
        }
    }
    text("time", "First reminder of the day, HH:MM, 24 hours")
    text("emoji", "One emoji used as icon")
    text("what_to_see", "What the proof photo must show, for example: a guitar")
}

val agentTools = listOf(
    AgentTool(
        "list_habits",
        "All habits with schedule, current and best streak, and whether they are due and done today.",
        JsonObject(emptyMap()),
        emptyList(),
    ) { _, habits, today ->
        AgentAnswer(
            buildJsonObject {
                put("today", today.toString())
                putJsonArray("habits") { habits.forEach { add(describe(it, today)) } }
            }.toString(),
        )
    },
    AgentTool(
        "habit_history",
        "The days a habit was done in the last days, whether the photo was recognised or the day marked by hand, and the note.",
        JsonObject(
            id + buildJsonObject {
                putJsonObject("last_days") {
                    put("type", "integer")
                    put("description", "How many days back, 30 if missing, at most 366")
                }
            },
        ),
        listOf("id"),
    ) { arguments, habits, today ->
        val h = find(arguments, habits)
        val back = ((arguments["last_days"] as? JsonPrimitive)?.intOrNull ?: 30).coerceIn(1, 366)
        val from = today.minus(DatePeriod(days = back - 1))
        AgentAnswer(
            buildJsonArray {
                for (day in h.done.filter { it in from..today }.sorted()) addJsonObject {
                    put("date", day.toString())
                    put("photo_recognised", h.proof(day).verified)
                    if (h.proof(day).note.isNotEmpty()) put("note", h.proof(day).note)
                }
            }.toString(),
        )
    },
    AgentTool(
        "add_habit",
        "Adds a habit. The user still has to prove it with a photo.",
        details,
        listOf("name", "days", "time", "what_to_see"),
    ) { arguments, habits, today ->
        val blank = Habit((habits.maxOfOrNull { it.id } ?: 0) + 1, "", Kind.OTHER, emptySet(), 0, emoji = "⭐")
        val h = change(blank, arguments)
        require(h.name.isNotEmpty() && h.days.isNotEmpty() && "time" in arguments) { "name, days and time are required" }
        AgentAnswer(describe(h, today).toString(), habits + h)
    },
    AgentTool(
        "update_habit",
        "Changes the given fields of a habit. Changing the days also changes how past streaks are counted.",
        JsonObject(id + details),
        listOf("id"),
    ) { arguments, habits, today ->
        val h = change(find(arguments, habits), arguments)
        AgentAnswer(describe(h, today).toString(), habits.map { if (it.id == h.id) h else it })
    },
)

private fun find(arguments: JsonObject, habits: List<Habit>): Habit {
    val id = (arguments["id"] as? JsonPrimitive)?.intOrNull
    return requireNotNull(habits.find { it.id == id }) { "No habit with id $id. Call list_habits first." }
}

private fun change(h: Habit, arguments: JsonObject): Habit {
    fun text(key: String, max: Int): String? {
        if (key !in arguments) return null
        val value = (arguments[key] as? JsonPrimitive)?.contentOrNull?.trim()
        require(!value.isNullOrEmpty() && value.length <= max && value.none { it.isISOControl() }) { "$key must be 1 to $max characters" }
        return value
    }
    val days = arguments["days"]?.let { list ->
        val names = (list as? JsonArray)?.map { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
        require(names.isNotEmpty() && names.all { it in weekdays }) { "days must be a list of: ${weekdays.joinToString()}" }
        names.map { weekdays.indexOf(it) + 1 }.toSet()
    }
    val time = text("time", 5)?.let {
        val parts = requireNotNull(Regex("([01]?[0-9]|2[0-3]):([0-5][0-9])").matchEntire(it)) { "time must be HH:MM" }.groupValues
        parts[1].toInt() * 60 + parts[2].toInt()
    }
    val emoji = text("emoji", 16)
    val see = text("what_to_see", 120)
    // Both only exist for a custom habit: a built-in one has its own icon and scene.
    val kind = if (emoji != null || see != null) Kind.OTHER else h.kind
    return h.copy(
        name = text("name", 80) ?: h.name,
        days = days ?: h.days,
        time = time ?: h.time,
        kind = kind,
        emoji = emoji ?: h.emoji ?: if (kind == Kind.OTHER) "⭐" else null,
        see = see ?: h.see,
    )
}

private fun describe(h: Habit, today: LocalDate) = buildJsonObject {
    val streaks = h.streaks(today)
    put("id", h.id)
    put("name", h.name)
    h.emoji?.let { put("emoji", it) }
    putJsonArray("days") { h.days.sorted().forEach { add(weekdays[it - 1]) } }
    put("time", formatTime(h.time))
    if (h.kind == Kind.OTHER) put("what_to_see", h.see)
    put("due_today", h.isDue(today))
    put("done_today", today in h.done)
    put("streak", streaks.now)
    put("best_streak", streaks.best)
}
