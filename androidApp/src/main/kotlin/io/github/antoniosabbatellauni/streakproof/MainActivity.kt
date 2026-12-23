package io.github.antoniosabbatellauni.streakproof

import android.content.Intent
import android.os.Bundle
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
import java.io.IOException

class MainActivity : ComponentActivity() {
    private val store by lazy { HabitStore(this) }
    private val reminders by lazy { Reminders(this) }
    private val phone by lazy { AndroidPhone(this) }
    private var today by mutableStateOf(now())
    private var habits by mutableStateOf<List<Habit>?>(null)

    private var asked by mutableStateOf<Int?>(null)

    private fun now() = java.time.LocalDate.now().toKotlinLocalDate()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        habits = store.read()
        if (savedInstanceState == null) readAsked(intent)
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
                asked,
                onAsked = { asked = null },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readAsked(intent)
    }

    override fun onResume() {
        super.onResume()
        phone.checkReminders()
        habits?.let { reminders.refresh(it) } // a forced stop drops the alarm
    }

    private fun readAsked(intent: Intent) {
        if (intent.hasExtra(EXTRA_HABIT)) asked = intent.getIntExtra(EXTRA_HABIT, 0)
    }

    private fun save(new: List<Habit>) {
        try {
            store.write(new)
        } catch (e: IOException) { // the file and the screen keep the previous state
            Log.e("StreakProof", "Habits not saved", e)
            Toast.makeText(this, R.string.not_saved, Toast.LENGTH_LONG).show()
            return
        }
        habits = new
        phone.deleteOrphans(new)
        reminders.refresh(new)
    }
}
