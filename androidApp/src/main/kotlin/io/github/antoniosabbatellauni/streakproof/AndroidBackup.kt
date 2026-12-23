package io.github.antoniosabbatellauni.streakproof

import android.content.Context
import android.net.Uri
import android.util.Log
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private const val HABITS = "habits.json"
private const val PHOTOS = "photos/"

/** A zip with habits.json and the photos it refers to. */
fun writeBackup(context: Context, to: Uri, habits: List<Habit>, photos: File): Boolean = try {
    val output = context.contentResolver.openOutputStream(to, "wt") ?: throw IOException("Cannot open the file")
    ZipOutputStream(output.buffered()).use { zip ->
        // A photo deleted by hand must not block the backup of the others.
        val names = habits.photoNames().filter { File(photos, it).exists() }.toSet()
        val complete = habits.map { h ->
            h.copy(proofs = h.proofs.mapValues { (_, p) -> if (p.photo in names) p else p.copy(photo = null) })
        }
        zip.putNextEntry(ZipEntry(HABITS))
        zip.write(encodeHabits(complete).encodeToByteArray())
        for (name in names) {
            zip.putNextEntry(ZipEntry(PHOTOS + name))
            File(photos, name).inputStream().use { it.copyTo(zip) }
        }
    }
    true
} catch (e: IOException) {
    Log.e("StreakProof", "Backup not written", e)
    false
}

/** Copies the photos of the backup into [photos] and returns its habits, or null when it is not a whole backup. */
fun readBackup(context: Context, from: Uri, photos: File): List<Habit>? {
    val temp = File(context.cacheDir, "restore")
    return try {
        temp.deleteRecursively()
        temp.mkdirs()
        var habits: List<Habit>? = null
        val input = context.contentResolver.openInputStream(from) ?: throw IOException("Cannot open the file")
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val name = (zip.nextEntry ?: break).name
                if (name == HABITS) habits = decodeBackup(zip.readBytes().decodeToString())
                val photo = name.removePrefix(PHOTOS)
                if (name != photo && isPhotoName(photo)) File(temp, photo).outputStream().use { zip.copyTo(it) }
            }
        }
        val names = requireNotNull(habits) { "No $HABITS" }.photoNames()
        require(names.all { File(temp, it).exists() }) { "Photos missing" }
        for (name in names) File(temp, name).copyTo(File(photos, name), overwrite = true)
        habits
    } catch (e: IOException) {
        Log.e("StreakProof", "Backup not read", e)
        null
    } catch (e: IllegalArgumentException) {
        Log.e("StreakProof", "Not a backup", e)
        null
    } finally {
        temp.deleteRecursively()
    }
}

fun List<Habit>.photoNames(): Set<String> = flatMap { it.proofs.values }.mapNotNull { it.photo }.toSet()
