package io.github.antoniosabbatellauni.streakproof

import android.content.Context
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** The habits, one copy per process: the screen, the reminders and the agent must not overwrite each other. Main thread only. */
class HabitStore private constructor(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "habits.json"))

    /** Null before the first habits are chosen. A damaged file throws: starting empty would overwrite the user's streaks. */
    var habits by mutableStateOf(if (file.baseFile.exists()) decodeHabits(file.readFully().decodeToString()) else null)
        private set

    /** Keeps the previous file and habits when it throws. */
    @Throws(IOException::class)
    fun write(new: List<Habit>) {
        var out: FileOutputStream? = null
        try {
            out = file.startWrite()
            out.write(encodeHabits(new).encodeToByteArray())
            file.finishWrite(out)
        } catch (e: IOException) {
            file.failWrite(out)
            throw e
        }
        habits = new
    }

    companion object {
        private var store: HabitStore? = null

        fun get(context: Context) = store ?: HabitStore(context.applicationContext).also { store = it }
    }
}
