package io.github.antoniosabbatellauni.streakproof

import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AgentToolsTest {
    private val today = LocalDate(2026, 12, 22) // Tuesday
    private val habits = listOf(suggested[0].copy(name = "Bed", done = setOf(today)))

    private fun call(tool: String, arguments: String) =
        agentTools.first { it.name == tool }.run(Json.parseToJsonElement(arguments).jsonObject, habits, today)

    @Test
    fun readsWithoutChanging() {
        val answer = call("list_habits", "{}")
        assertTrue("\"streak\":1" in answer.text && "\"done_today\":true" in answer.text, answer.text)
        assertNull(answer.habits)
        assertTrue("2026-12-22" in call("habit_history", """{"id":1}""").text)
    }

    @Test
    fun addsAndChanges() {
        val added = call("add_habit", """{"name":"Guitar","days":["tuesday"],"time":"19:05","what_to_see":"a guitar"}""").habits!!
        assertEquals(Habit(2, "Guitar", Kind.OTHER, setOf(2), 19 * 60 + 5, emoji = "⭐", see = "a guitar"), added.last())
        val changed = call("update_habit", """{"id":1,"time":"7:30"}""").habits!!
        assertEquals(habits[0].copy(time = 450), changed.single())
    }

    @Test
    fun refusesWrongArguments() {
        for ((tool, arguments) in listOf(
            "add_habit" to """{"name":"x","days":[],"time":"19:00","what_to_see":"x"}""",
            "add_habit" to """{"name":" ","days":["monday"],"time":"19:00","what_to_see":"x"}""",
            "add_habit" to """{"name":"x","days":["monday"],"what_to_see":"x"}""",
            "update_habit" to """{"id":1,"time":"25:00"}""",
            "update_habit" to """{"id":9,"name":"x"}""",
        )) assertFailsWith<IllegalArgumentException>(arguments) { call(tool, arguments) }
    }
}
