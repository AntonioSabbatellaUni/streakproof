package io.github.antoniosabbatellauni.streakproof

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class HabitTest {
    private fun d(day: Int) = LocalDate(2026, 12, day) // 1 December 2026 is a Tuesday
    private fun habit(days: Set<Int>, vararg done: Int) =
        Habit(1, "x", Kind.READ, days, 0, done.map(::d).toSet())

    @Test
    fun openTodayKeepsTheStreak() {
        assertEquals(2, habit(everyDay, 20, 21).streaks(d(22)).now)
        assertEquals(3, habit(everyDay, 20, 21, 22).streaks(d(22)).now)
    }

    @Test
    fun missedDayBreaksTheStreak() {
        assertEquals(0, habit(everyDay, 19, 20).streaks(d(22)).now)
        assertEquals(1, habit(everyDay, 19, 20, 22).streaks(d(22)).now)
        assertEquals(0, habit(everyDay).streaks(d(22)).now)
    }

    @Test
    fun daysOffDoNotBreakTheStreak() {
        // Monday, Wednesday, Friday: 16, 18 and 21 December
        assertEquals(3, habit(setOf(1, 3, 5), 16, 18, 21).streaks(d(22)).now)
        assertEquals(1, habit(setOf(1, 3, 5), 16, 21).streaks(d(22)).now)
    }

    @Test
    fun bestStreakIsKept() {
        assertEquals(Streaks(1, 3), habit(everyDay, 10, 11, 12, 22).streaks(d(22)))
    }

    @Test
    fun habitsSavedBeforePhotosStillLoad() {
        val old = """[{"id":1,"name":"x","kind":"READ","days":[1],"time":0,"done":["2026-12-21"]}]"""
        assertEquals(1, decodeHabits(old).single().streaks(d(22)).now)
    }

    @Test
    fun everyHabitIsAnAnswerOfItsQuestion() {
        for (h in suggested + habit(everyDay).copy(kind = Kind.OTHER, see = "a guitar")) {
            assertTrue("\"key\":\"${sceneKey(h)}\"" in sceneQuestion(h), h.kind.name)
        }
    }

    @Test
    fun aBackupCannotPointOutsideThePhotoFolder() {
        val good = habit(everyDay).mark(d(8), Proof("123.jpg"))
        assertEquals(listOf(good), decodeBackup(encodeHabits(listOf(good))))
        for (bad in listOf(habit(everyDay).mark(d(8), Proof("../habits.json")), habit(emptySet()))) {
            assertFailsWith<IllegalArgumentException> { decodeBackup(encodeHabits(listOf(bad))) }
        }
        assertFailsWith<IllegalArgumentException> { decodeBackup("not json") }
    }

    @Test
    fun remindsUntilDoneOrMidnight() {
        val evening = habit(setOf(2)).copy(time = 21 * 60)
        assertEquals(listOf(1260, 1275, 1290, 1305, 1320, 1380), evening.reminders(d(22)))
        assertEquals(emptyList(), evening.reminders(d(23)))
        assertEquals(emptyList(), evening.mark(d(22), Proof()).reminders(d(22)))
    }

    @Test
    fun savedHabitsReadBackEqual() {
        val habits = suggested + habit(setOf(2), 1, 8).copy(kind = Kind.OTHER, emoji = "🎸", see = "a guitar").mark(d(8), Proof("1.jpg", true, "ok"))
        assertEquals(habits, decodeHabits(encodeHabits(habits)))
    }
}
