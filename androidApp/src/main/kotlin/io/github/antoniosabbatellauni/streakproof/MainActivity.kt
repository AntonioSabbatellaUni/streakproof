package io.github.antoniosabbatellauni.streakproof

import android.os.Bundle
import android.util.AtomicFile
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.toKotlinLocalDate
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class MainActivity : ComponentActivity() {
    private val file by lazy { AtomicFile(File(filesDir, "habits.json")) }
    private val phone by lazy { AndroidPhone(this) }
    private var today by mutableStateOf(now())
    private var habits by mutableStateOf<List<Habit>?>(null)

    private fun now() = java.time.LocalDate.now().toKotlinLocalDate()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A damaged file must crash here: starting empty would overwrite the user's streaks.
        if (file.baseFile.exists()) habits = decodeHabits(file.readFully().decodeToString())
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) { // follows midnight and clock changes while the app is open
                    today = now()
                    delay(30_000)
                }
            }
        }
        enableEdgeToEdge()
        setContent {
            App(
                phone,
                if (isSystemInDarkTheme()) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this),
                today,
                habits,
                onChange = ::save,
            )
        }
    }

    private fun save(new: List<Habit>) {
        var out: FileOutputStream? = null
        try {
            out = file.startWrite()
            out.write(encodeHabits(new).encodeToByteArray())
            file.finishWrite(out)
        } catch (e: IOException) { // the file and the screen keep the previous state
            Log.e("StreakProof", "Habits not saved", e)
            file.failWrite(out)
            Toast.makeText(this, R.string.not_saved, Toast.LENGTH_LONG).show()
            return
        }
        habits = new
        phone.deleteOrphans(new)
    }
}
