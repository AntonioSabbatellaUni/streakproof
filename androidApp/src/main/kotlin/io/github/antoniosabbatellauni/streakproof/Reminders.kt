package io.github.antoniosabbatellauni.streakproof

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import kotlinx.datetime.toKotlinLocalDate
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

const val EXTRA_HABIT = "habit"
private const val ACTION_REMIND = "remind"
private const val ACTION_SNOOZE = "snooze"
private const val CHANNEL = "reminders"

/** One alarm at a time, for the next reminder of any habit. It is set again after every change. */
class Reminders(private val context: Context) {
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val prefs = context.getSharedPreferences("reminders", 0)

    /** Clears what is no longer open and sets the next alarm. With [notify] it also shows what came due since the last time. */
    fun refresh(habits: List<Habit>, notify: Boolean = false) {
        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        val last = prefs.getString("last", null)?.let(LocalDateTime::parse)
            ?.coerceAtMost(now) ?: now // the clock moves back when travelling west
        val open = habits.filter { it.reminders(today.toKotlinLocalDate()).isNotEmpty() }
        for (shown in notifications.activeNotifications) {
            if (shown.notification.channelId == CHANNEL && open.none { it.id == shown.id }) notifications.cancel(shown.id)
        }
        if (notify) for (h in open) if (times(h, today).any { it > last && it <= now }) show(h, today)
        if (notify || !prefs.contains("last")) prefs.edit().putString("last", now.toString()).apply()

        val next = (0L..7L).flatMap { d -> habits.flatMap { times(it, today.plusDays(d)) } }.filter { it > now }.minOrNull()
        val alarm = broadcast(ACTION_REMIND, 0)
        if (next == null) return alarms.cancel(alarm)
        val at = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm)
    }

    /** A snoozed habit is silent until the end of the snooze, which is a reminder too. */
    private fun times(h: Habit, day: LocalDate): List<LocalDateTime> {
        val times = h.reminders(day.toKotlinLocalDate()).map { day.atTime(it / 60, it % 60) }
        val snooze = prefs.getString("snooze${h.id}", null)?.let(LocalDateTime::parse) ?: return times
        // Longer than a snooze can be: the clock has moved back since.
        val stale = snooze > LocalDateTime.now().plusHours(1)
        return if (times.isEmpty() || stale || snooze.toLocalDate() != day) times else times.filter { it > snooze } + snooze
    }

    fun snooze(id: Int) {
        prefs.edit().putString("snooze$id", LocalDateTime.now().plusHours(1).toString()).apply()
        notifications.cancel(id)
    }

    private fun show(h: Habit, today: LocalDate) {
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.reminders), NotificationManager.IMPORTANCE_HIGH),
        )
        val streak = h.streaks(today.toKotlinLocalDate()).now
        // The data tells the intents of two habits apart, extras do not.
        val photo = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).setData(Uri.parse("habit:${h.id}")).putExtra(EXTRA_HABIT, h.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        fun action(text: Int, intent: PendingIntent) =
            Notification.Action.Builder(Icon.createWithResource(context, R.drawable.ic_reminder), context.getString(text), intent).build()
        notifications.notify(
            h.id,
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_reminder)
                .setContentTitle(context.getString(R.string.reminder_title, listOfNotNull(h.emoji, h.name).joinToString(" ")))
                .setContentText(if (streak > 0) context.getString(R.string.reminder_streak, streak) else context.getString(R.string.reminder_text))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setContentIntent(photo)
                .setAutoCancel(true)
                .addAction(action(R.string.take_photo, photo))
                .addAction(action(R.string.snooze, broadcast(ACTION_SNOOZE, h.id)))
                .build(),
        )
    }

    private fun broadcast(action: String, id: Int) = PendingIntent.getBroadcast(
        context,
        id,
        Intent(context, ReminderReceiver::class.java).setAction(action).putExtra(EXTRA_HABIT, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/** The alarm, the snooze button, and the system events that drop or move alarms. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val habits = HabitStore.get(context).habits ?: return
        val reminders = Reminders(context)
        if (intent.action == ACTION_SNOOZE) reminders.snooze(intent.getIntExtra(EXTRA_HABIT, 0))
        reminders.refresh(habits, notify = intent.action != ACTION_SNOOZE)
    }
}
