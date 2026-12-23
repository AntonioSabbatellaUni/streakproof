package io.github.antoniosabbatellauni.streakproof

import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class HabitStore(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "habits.json"))

    /** Null before the first habits are chosen. A damaged file throws: starting empty would overwrite the user's streaks. */
    fun read(): List<Habit>? = if (file.baseFile.exists()) decodeHabits(file.readFully().decodeToString()) else null

    /** Keeps the previous file when it throws. */
    @Throws(IOException::class)
    fun write(habits: List<Habit>) {
        var out: FileOutputStream? = null
        try {
            out = file.startWrite()
            out.write(encodeHabits(habits).encodeToByteArray())
            file.finishWrite(out)
        } catch (e: IOException) {
            file.failWrite(out)
            throw e
        }
    }
}
