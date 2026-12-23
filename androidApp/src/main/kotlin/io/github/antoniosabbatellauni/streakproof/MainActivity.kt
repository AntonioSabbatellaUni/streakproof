package io.github.antoniosabbatellauni.streakproof

import android.os.Bundle
import android.util.AtomicFile
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.emoji2.emojipicker.EmojiPickerView
import kotlinx.datetime.toKotlinLocalDate
import java.io.File

class MainActivity : ComponentActivity() {
    private val file by lazy { AtomicFile(File(filesDir, "habits.json")) }
    private var today by mutableStateOf(now())
    private var habits by mutableStateOf<List<Habit>?>(null)

    private fun now() = java.time.LocalDate.now().toKotlinLocalDate()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A damaged file must crash here: starting empty would overwrite the user's streaks.
        if (file.baseFile.exists()) habits = decodeHabits(file.readFully().decodeToString())
        enableEdgeToEdge()
        setContent {
            App(
                if (isSystemInDarkTheme()) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this),
                today,
                habits,
                onChange = ::save,
                onBack = { BackHandler(onBack = it) },
                emojiPicker = { onPick ->
                    AndroidView(
                        { EmojiPickerView(it).apply { setOnEmojiPickedListener { e -> onPick(e.emoji) } } },
                        Modifier.fillMaxSize(),
                    )
                },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        today = now()
    }

    private fun save(new: List<Habit>) {
        val out = file.startWrite()
        try {
            out.write(encodeHabits(new).encodeToByteArray())
            file.finishWrite(out)
        } catch (e: java.io.IOException) {
            file.failWrite(out)
            throw e
        }
        habits = new
    }
}
